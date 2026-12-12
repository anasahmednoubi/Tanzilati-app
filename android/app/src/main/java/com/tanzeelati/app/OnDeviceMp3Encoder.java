package com.tanzeelati.app;

import android.media.AudioFormat;
import android.media.MediaCodec;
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
        if (inputMedia == null || !inputMedia.exists() || inputMedia.length() == 0) {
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

            decoder = MediaCodec.createDecoderByType(inMime);
            decoder.configure(inFormat, null, null, 0);
            decoder.start();

            outStream = new BufferedOutputStream(new FileOutputStream(outMp3), 32768);

            MediaCodec.BufferInfo decInfo = new MediaCodec.BufferInfo();
            boolean extractorDone = false;
            boolean decoderDone = false;
            long startMs = System.currentTimeMillis();
            long lastProgressMs = 0L;
            long totalEncodedBytes = 0L;
            byte[] mp3Buf = new byte[65536];

            while (!decoderDone) {
                if (cancelled != null && cancelled.get()) {
                    return false;
                }
                if (System.currentTimeMillis() - startMs > 300_000L) {
                    return false;
                }

                if (!extractorDone) {
                    int inIdx = decoder.dequeueInputBuffer(5000);
                    if (inIdx >= 0) {
                        ByteBuffer inBuf = decoder.getInputBuffer(inIdx);
                        if (inBuf != null) {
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

                int outIdx = decoder.dequeueOutputBuffer(decInfo, 5000);
                if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    MediaFormat outFmt = decoder.getOutputFormat();
                    if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                        sampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE);
                    }
                    if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                        rawChannels = Math.max(1, outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT));
                    }
                    if (android.os.Build.VERSION.SDK_INT >= 24 && outFmt.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                        pcmEncoding = outFmt.getInteger(MediaFormat.KEY_PCM_ENCODING);
                    }
                    if (lame == null) {
                        lame = new Lame();
                        gfp = initLameSession(lame, sampleRate, rawChannels, targetBitrateKbps);
                        if (gfp == null) return false;
                    }
                } else if (outIdx >= 0) {
                    if (lame == null) {
                        lame = new Lame();
                        gfp = initLameSession(lame, sampleRate, rawChannels, targetBitrateKbps);
                        if (gfp == null) return false;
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
                        int bytesPerSample = (pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT)
                            ? 4
                            : (pcmEncoding == AudioFormat.ENCODING_PCM_8BIT ? 1 : 2);
                        int frameStride = bytesPerSample * rawChannels;
                        int numSamples = rawPcm.length / Math.max(1, frameStride);

                        if (numSamples > 0) {
                            int[] left = new int[numSamples];
                            int[] right = new int[numSamples];
                            ByteBuffer bb = ByteBuffer.wrap(rawPcm).order(ByteOrder.LITTLE_ENDIAN);

                            for (int i = 0; i < numSamples; i++) {
                                int baseByte = i * frameStride;
                                int lVal = readPcmSample32(bb, baseByte, pcmEncoding);
                                int rVal = outCh == 2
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
            return success;
        } catch (Throwable ignored) {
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

    private static int readPcmSample32(ByteBuffer bb, int byteOffset, int pcmEncoding) {
        if (pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT) {
            float f = bb.getFloat(byteOffset);
            if (f > 1.0f) f = 1.0f;
            if (f < -1.0f) f = -1.0f;
            return Math.round(f * 2147483647.0f);
        }
        if (pcmEncoding == AudioFormat.ENCODING_PCM_8BIT) {
            int s = (bb.get(byteOffset) & 0xFF) ^ 0x80;
            return s << 24;
        }
        // Standard 16-bit signed LE PCM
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
        if (safeSampleRate < 32000 && bitrate > 160) {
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
