package com.tanzeelati.app;

import android.media.AudioFormat;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaCodecList;
import android.media.MediaExtractor;
import android.media.MediaFormat;

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.concurrent.atomic.AtomicBoolean;

import de.sciss.jump3r.mp3.BRHist;
import de.sciss.jump3r.mp3.BitStream;
import de.sciss.jump3r.mp3.GainAnalysis;
import de.sciss.jump3r.mp3.GetAudio;
import de.sciss.jump3r.mp3.ID3Tag;
import de.sciss.jump3r.mp3.Lame;
import de.sciss.jump3r.mp3.LameGlobalFlags;
import de.sciss.jump3r.mp3.MPEGMode;
import de.sciss.jump3r.mp3.Parse;
import de.sciss.jump3r.mp3.Presets;
import de.sciss.jump3r.mp3.Quantize;
import de.sciss.jump3r.mp3.QuantizePVT;
import de.sciss.jump3r.mp3.Reservoir;
import de.sciss.jump3r.mp3.Takehiro;
import de.sciss.jump3r.mp3.VBRTag;
import de.sciss.jump3r.mp3.Version;
import de.sciss.jump3r.mpg.Common;
import de.sciss.jump3r.mpg.Interface;
import de.sciss.jump3r.mpg.MPGLib;

/**
 * Pure-Java on-device MP3 encoder built on Android MediaCodec PCM decoding + jump3r LAME MP3 encoding.
 * Avoids desktop javax.sound.sampled dependencies and requires no native NDK/JNI binaries.
 */
final class OnDeviceMp3Encoder {

    interface ProgressListener {
        void onProgress(double ratio);
    }

    private OnDeviceMp3Encoder() {}

    static boolean encodeToMp3(
        File inputMedia,
        File outMp3,
        int targetBitrateKbps,
        AtomicBoolean cancelled,
        ProgressListener progressListener
    ) {
        return encodeToMp3(inputMedia, outMp3, targetBitrateKbps, cancelled, progressListener, null);
    }

    static boolean encodeToMp3(
        File inputMedia,
        File outMp3,
        int targetBitrateKbps,
        AtomicBoolean cancelled,
        ProgressListener progressListener,
        StringBuilder diagOut
    ) {
        if (inputMedia == null || !inputMedia.exists() || inputMedia.length() == 0) {
            appendDiag(diagOut, "EMPTY_INPUT");
            return false;
        }
        MediaExtractor extractor = new MediaExtractor();
        MediaCodec decoder = null;
        OutputStream outStream = null;
        Lame lame = null;
        LameGlobalFlags gfp = null;
        boolean success = false;

        try {
            extractor.setDataSource(inputMedia.getAbsolutePath());
            int aTrackIdx = -1;
            MediaFormat inFormat = null;
            String inMime = null;
            for (int i = 0; i < extractor.getTrackCount(); i++) {
                MediaFormat fmt = extractor.getTrackFormat(i);
                String mime = fmt.getString(MediaFormat.KEY_MIME);
                if (mime != null && mime.startsWith("audio/")) {
                    aTrackIdx = i;
                    inFormat = fmt;
                    inMime = mime;
                    break;
                }
            }
            if (aTrackIdx < 0 || inFormat == null || inMime == null) {
                appendDiag(diagOut, "NO_AUDIO_TRACK");
                return false;
            }
            extractor.selectTrack(aTrackIdx);

            long durationUs = inFormat.containsKey(MediaFormat.KEY_DURATION)
                ? inFormat.getLong(MediaFormat.KEY_DURATION)
                : 0L;
            int sampleRate = inFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)
                ? inFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                : 44100;
            int rawChannels = inFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)
                ? Math.max(1, inFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT))
                : 2;
            int pcmEncoding = AudioFormat.ENCODING_PCM_16BIT;

            decoder = createDecoderWithFallback(inFormat, inMime);
            if (decoder == null) {
                appendDiag(diagOut, "DECODER_INIT_FAILED:" + inMime);
                return false;
            }
            decoder.start();

            outStream = new BufferedOutputStream(new FileOutputStream(outMp3), 32768);

            MediaCodec.BufferInfo decInfo = new MediaCodec.BufferInfo();
            boolean extractorDone = false;
            boolean decoderDone = false;
            long startMs = System.currentTimeMillis();
            long lastProgressMs = 0L;
            long totalEncodedBytes = 0L;
            int idleAfterEos = 0;
            byte[] mp3Buf = new byte[65536];

            while (!decoderDone) {
                if (cancelled != null && cancelled.get()) {
                    appendDiag(diagOut, "CANCELLED");
                    return false;
                }
                if (System.currentTimeMillis() - startMs > 300_000L) {
                    appendDiag(diagOut, "ENCODE_TIMEOUT");
                    return false;
                }

                if (!extractorDone) {
                    int inIdx = decoder.dequeueInputBuffer(5000);
                    if (inIdx >= 0) {
                        ByteBuffer inBuf = decoder.getInputBuffer(inIdx);
                        if (inBuf != null) {
                            inBuf.clear();
                            long sampleSize = -1L;
                            try {
                                sampleSize = extractor.getSampleSize();
                            } catch (Throwable ignored) {}
                            if (sampleSize > inBuf.remaining()) {
                                // Skip oversized frame that exceeds decoder input buffer capacity to avoid BufferOverflow/IllegalArgumentException
                                boolean advanced = extractor.advance();
                                decoder.queueInputBuffer(inIdx, 0, 0, 0L, advanced ? 0 : MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                                if (!advanced) extractorDone = true;
                            } else {
                                int sz = extractor.readSampleData(inBuf, 0);
                                if (sz < 0) {
                                    decoder.queueInputBuffer(
                                        inIdx,
                                        0,
                                        0,
                                        0L,
                                        MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                    );
                                    extractorDone = true;
                                } else {
                                    long pts = Math.max(0L, extractor.getSampleTime());
                                    decoder.queueInputBuffer(inIdx, 0, sz, pts, 0);
                                    extractor.advance();
                                }
                            }
                        }
                    }
                }

                int outIdx = decoder.dequeueOutputBuffer(decInfo, 5000);
                if (outIdx == MediaCodec.INFO_OUTPUT_BUFFERS_CHANGED) {
                    idleAfterEos = 0;
                } else if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    idleAfterEos = 0;
                    MediaFormat outFmt = decoder.getOutputFormat();
                    int nextSr = outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)
                        ? outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        : sampleRate;
                    int nextCh = outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)
                        ? Math.max(1, outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT))
                        : rawChannels;
                    int nextEnc = pcmEncoding;
                    if (android.os.Build.VERSION.SDK_INT >= 24 && outFmt.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                        nextEnc = outFmt.getInteger(MediaFormat.KEY_PCM_ENCODING);
                    }
                    boolean fmtChanged = (nextSr != sampleRate) || (nextCh != rawChannels);
                    sampleRate = nextSr;
                    rawChannels = nextCh;
                    pcmEncoding = nextEnc;

                    if (lame == null || (fmtChanged && totalEncodedBytes == 0L)) {
                        if (lame != null && gfp != null) {
                            try { lame.lame_close(gfp); } catch (Throwable ignored) {}
                        }
                        lame = new Lame();
                        gfp = initLameSession(lame, sampleRate, rawChannels, targetBitrateKbps);
                        if (gfp == null) {
                            appendDiag(diagOut, "LAME_INIT_FAILED:" + sampleRate);
                            return false;
                        }
                    }
                } else if (outIdx >= 0) {
                    idleAfterEos = 0;
                    if (lame == null) {
                        lame = new Lame();
                        gfp = initLameSession(lame, sampleRate, rawChannels, targetBitrateKbps);
                        if (gfp == null) {
                            appendDiag(diagOut, "LAME_INIT_FAILED:" + sampleRate);
                            return false;
                        }
                    }

                    ByteBuffer outBuf = decoder.getOutputBuffer(outIdx);
                    if (outBuf != null
                        && decInfo.size > 0
                        && (decInfo.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                        outBuf.position(decInfo.offset);
                        outBuf.limit(decInfo.offset + decInfo.size);
                        byte[] rawPcm = new byte[decInfo.size];
                        outBuf.get(rawPcm);

                        int outCh = rawChannels >= 2 ? 2 : 1;
                        int bytesPerSample = bytesPerPcmSample(pcmEncoding);
                        int frameStride = bytesPerSample * rawChannels;
                        int numSamples = rawPcm.length / Math.max(1, frameStride);

                        if (numSamples > 0) {
                            int[] left = new int[numSamples];
                            int[] right = new int[numSamples];
                            ByteBuffer bb = ByteBuffer.wrap(rawPcm).order(ByteOrder.LITTLE_ENDIAN);

                            for (int i = 0; i < numSamples; i++) {
                                int baseByte = i * frameStride;
                                int lVal = (baseByte + bytesPerSample <= rawPcm.length)
                                    ? readPcmSample32(bb, baseByte, pcmEncoding)
                                    : 0;
                                int rVal = (outCh == 2 && baseByte + (2 * bytesPerSample) <= rawPcm.length)
                                    ? readPcmSample32(bb, baseByte + bytesPerSample, pcmEncoding)
                                    : lVal;
                                left[i] = lVal;
                                right[i] = rVal;
                            }

                            int neededMp3Size = Math.max(8192, (int) Math.ceil(1.25 * numSamples) + 7200);
                            if (mp3Buf.length < neededMp3Size) {
                                mp3Buf = new byte[neededMp3Size];
                            }

                            int encoded = lame.lame_encode_buffer_int(
                                gfp,
                                left,
                                right,
                                numSamples,
                                mp3Buf,
                                0,
                                mp3Buf.length
                            );
                            if (encoded > 0) {
                                outStream.write(mp3Buf, 0, encoded);
                                totalEncodedBytes += encoded;
                            }
                        }

                        if (progressListener != null && durationUs > 0L) {
                            long now = System.currentTimeMillis();
                            if (now - lastProgressMs >= 250L) {
                                double ratio = Math.max(0.0, Math.min(1.0, (double) decInfo.presentationTimeUs / (double) durationUs));
                                progressListener.onProgress(ratio);
                                lastProgressMs = now;
                            }
                        }
                    }

                    decoder.releaseOutputBuffer(outIdx, false);
                    if ((decInfo.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        decoderDone = true;
                    }
                } else if (extractorDone && outIdx == MediaCodec.INFO_TRY_AGAIN_LATER) {
                    idleAfterEos++;
                    if (idleAfterEos > 500) {
                        decoderDone = true;
                    }
                }
            }

            if (lame != null && gfp != null) {
                int flushed = lame.lame_encode_flush(gfp, mp3Buf, 0, mp3Buf.length);
                if (flushed > 0) {
                    outStream.write(mp3Buf, 0, flushed);
                    totalEncodedBytes += flushed;
                }
                outStream.flush();
                if (progressListener != null) {
                    progressListener.onProgress(1.0);
                }
            }

            success = totalEncodedBytes > 512 && outMp3.exists() && outMp3.length() > 512;
            if (!success) {
                appendDiag(diagOut, "EMPTY_MP3_OUT");
            }
            return success;
        } catch (Throwable t) {
            appendDiag(diagOut, t.getClass().getSimpleName() + ":" + (t.getMessage() != null ? t.getMessage() : ""));
            return false;
        } finally {
            if (lame != null && gfp != null) {
                try { lame.lame_close(gfp); } catch (Throwable ignored) {}
            }
            try { if (outStream != null) outStream.close(); } catch (Throwable ignored) {}
            try {
                if (decoder != null) {
                    decoder.stop();
                    decoder.release();
                }
            } catch (Throwable ignored) {}
            try { extractor.release(); } catch (Throwable ignored) {}
            if (!success && outMp3 != null && outMp3.exists()) {
                outMp3.delete();
            }
        }
    }

    private static MediaCodec createDecoderWithFallback(MediaFormat inFormat, String inMime) {
        MediaCodec dec = null;
        try {
            dec = MediaCodec.createDecoderByType(inMime);
            dec.configure(inFormat, null, null, 0);
            return dec;
        } catch (Throwable ignored) {
            if (dec != null) {
                try { dec.release(); } catch (Throwable ignored2) {}
                dec = null;
            }
        }
        try {
            MediaCodecList list = new MediaCodecList(MediaCodecList.ALL_CODECS);
            String matchedName = list.findDecoderForFormat(inFormat);
            if (matchedName != null && !matchedName.isEmpty()) {
                try {
                    dec = MediaCodec.createByCodecName(matchedName);
                    dec.configure(inFormat, null, null, 0);
                    return dec;
                } catch (Throwable ignored) {
                    if (dec != null) {
                        try { dec.release(); } catch (Throwable ignored2) {}
                        dec = null;
                    }
                }
            }
            for (MediaCodecInfo info : list.getCodecInfos()) {
                if (info.isEncoder()) continue;
                for (String type : info.getSupportedTypes()) {
                    if (type.equalsIgnoreCase(inMime)) {
                        MediaCodec cand = null;
                        try {
                            cand = MediaCodec.createByCodecName(info.getName());
                            cand.configure(inFormat, null, null, 0);
                            return cand;
                        } catch (Throwable ignored) {
                            if (cand != null) {
                                try { cand.release(); } catch (Throwable ignored2) {}
                            }
                        }
                    }
                }
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private static int bytesPerPcmSample(int pcmEncoding) {
        if (pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT || pcmEncoding == 22 /* ENCODING_PCM_32BIT */) {
            return 4;
        }
        if (pcmEncoding == 21 /* ENCODING_PCM_24BIT_PACKED */) {
            return 3;
        }
        if (pcmEncoding == AudioFormat.ENCODING_PCM_8BIT) {
            return 1;
        }
        return 2;
    }

    private static void appendDiag(StringBuilder sb, String msg) {
        if (sb == null || msg == null || msg.isEmpty()) return;
        if (sb.length() > 0) sb.append("; ");
        sb.append(msg);
    }

    private static int readPcmSample32(ByteBuffer bb, int byteOffset, int pcmEncoding) {
        if (pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT) {
            float f = bb.getFloat(byteOffset);
            if (f > 1.0f) f = 1.0f;
            if (f < -1.0f) f = -1.0f;
            return Math.round(f * 2147483647.0f);
        }
        if (pcmEncoding == 22 /* ENCODING_PCM_32BIT */) {
            return bb.getInt(byteOffset);
        }
        if (pcmEncoding == 21 /* ENCODING_PCM_24BIT_PACKED */) {
            int b0 = bb.get(byteOffset) & 0xFF;
            int b1 = bb.get(byteOffset + 1) & 0xFF;
            int b2 = bb.get(byteOffset + 2);
            int val24 = (b2 << 24) | (b1 << 16) | (b0 << 8);
            return val24;
        }
        if (pcmEncoding == AudioFormat.ENCODING_PCM_8BIT) {
            int s = (bb.get(byteOffset) & 0xFF) ^ 0x80;
            return s << 24;
        }
        short s = bb.getShort(byteOffset);
        return ((int) s) << 16;
    }

    private static LameGlobalFlags initLameSession(
        Lame lame,
        int sampleRate,
        int rawChannels,
        int targetBitrateKbps
    ) {
        GetAudio gaud = new GetAudio();
        GainAnalysis ga = new GainAnalysis();
        BitStream bs = new BitStream();
        Presets p = new Presets();
        QuantizePVT qupvt = new QuantizePVT();
        Quantize qu = new Quantize();
        VBRTag vbr = new VBRTag();
        Version ver = new Version();
        ID3Tag id3 = new ID3Tag();
        Reservoir rv = new Reservoir();
        Takehiro tak = new Takehiro();
        Parse parse = new Parse();
        new BRHist();
        MPGLib mpg = new MPGLib();
        Interface intf = new Interface();
        Common common = new Common();

        lame.setModules(ga, bs, p, qupvt, qu, vbr, ver, id3, mpg);
        bs.setModules(ga, mpg, ver, vbr);
        id3.setModules(bs, ver);
        p.setModules(lame);
        qu.setModules(bs, rv, qupvt, tak);
        qupvt.setModules(tak, rv, lame.enc.psy);
        rv.setModules(bs);
        tak.setModules(qupvt);
        vbr.setModules(lame, bs, ver);
        gaud.setModules(parse, mpg);
        parse.setModules(ver, id3, p);
        mpg.setModules(intf, common);
        intf.setModules(vbr, common);

        int outChannels = rawChannels >= 2 ? 2 : 1;
        int safeSampleRate = sampleRate > 0 ? sampleRate : 44100;
        int bitrate = targetBitrateKbps >= 256 ? 320 : 192;
        if (safeSampleRate < 16000 && bitrate > 64) {
            bitrate = 64;
        } else if (safeSampleRate < 32000 && bitrate > 160) {
            bitrate = 160;
        }

        LameGlobalFlags gfp = lame.lame_init();
        gfp.num_channels = outChannels;
        gfp.in_samplerate = safeSampleRate;
        gfp.out_samplerate = safeSampleRate;
        gfp.mode = outChannels == 1 ? MPEGMode.MONO : MPEGMode.JOINT_STEREO;
        gfp.brate = bitrate;
        gfp.quality = 2; // High quality CBR encoding
        id3.id3tag_init(gfp);
        gfp.write_id3tag_automatic = false;
        gfp.findReplayGain = false;

        int rc = lame.lame_init_params(gfp);
        if (rc < 0) {
            return null;
        }
        return gfp;
    }
}
