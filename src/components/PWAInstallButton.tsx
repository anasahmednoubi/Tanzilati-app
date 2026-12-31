import React, { useState } from 'react';
import { Download, PlusSquare, Share, Smartphone, X } from 'lucide-react';
import { usePWAInstall } from '../hooks/usePWAInstall';

interface PWAInstallButtonProps {
  lang: 'ar' | 'en';
}

export const PWAInstallButton: React.FC<PWAInstallButtonProps> = ({ lang }) => {
  const { isInstallable, isInstalled, isIOS, isNative, install } = usePWAInstall();
  const [showIOSGuide, setShowIOSGuide] = useState(false);

  if (isNative || isInstalled) return null;

  const isAr = lang === 'ar';

  if (isInstallable) {
    return (
      <button
        type="button"
        onClick={() => void install()}
        className="mt-3 flex w-full items-center justify-center gap-2 rounded-xl px-4 py-2.5 text-sm font-semibold text-white transition active:scale-[0.98]"
        style={{ backgroundColor: 'var(--ab, #059669)' }}
      >
        <Download size={16} strokeWidth={2.3} />
        <span>{isAr ? 'تثبيت التطبيق على جهازك' : 'Install App on Device'}</span>
      </button>
    );
  }

  if (isIOS) {
    return (
      <>
        <button
          type="button"
          onClick={() => setShowIOSGuide(true)}
          className="mt-3 flex w-full items-center justify-center gap-2 rounded-xl px-4 py-2.5 text-sm font-semibold text-white transition active:scale-[0.98]"
          style={{ backgroundColor: 'var(--ab, #059669)' }}
        >
          <Smartphone size={16} strokeWidth={2.2} />
          <span>{isAr ? 'تثبيت التطبيق على iPhone' : 'Install on iPhone / iPad'}</span>
        </button>

        {showIOSGuide && (
          <div
            className="fixed inset-0 z-[1200] flex items-end justify-center bg-black/65 p-4 backdrop-blur-sm sm:items-center"
            role="dialog"
            aria-modal="true"
            onClick={() => setShowIOSGuide(false)}
          >
            <div
              className="w-full max-w-sm rounded-2xl border p-5 shadow-2xl"
              style={{
                backgroundColor: 'var(--card, #14171c)',
                borderColor: 'var(--lbd, rgba(255,255,255,0.12))',
                color: 'var(--fg, #f3f4f6)',
              }}
              dir={isAr ? 'rtl' : 'ltr'}
              onClick={(e) => e.stopPropagation()}
            >
              <div className="mb-3 flex items-center justify-between gap-3">
                <h3 className="text-base font-bold">
                  {isAr ? 'تثبيت تنزيلاتي على الآيفون' : 'Install on iPhone / iPad'}
                </h3>
                <button
                  type="button"
                  onClick={() => setShowIOSGuide(false)}
                  aria-label={isAr ? 'إغلاق' : 'Close'}
                  className="flex h-8 w-8 items-center justify-center rounded-full border border-white/10 opacity-80 hover:opacity-100"
                >
                  <X size={16} />
                </button>
              </div>

              <div className="space-y-3 text-sm leading-relaxed opacity-90">
                <div className="flex items-start gap-2.5">
                  <Share size={18} className="mt-0.5 shrink-0" style={{ color: 'var(--ab, #059669)' }} />
                  <p>
                    {isAr
                      ? '1. افتح هذا الرابط في Safari واضغط على زر المشاركة بالأسفل.'
                      : '1. Open this link in Safari and tap the Share button at the bottom.'}
                  </p>
                </div>
                <div className="flex items-start gap-2.5">
                  <PlusSquare size={18} className="mt-0.5 shrink-0" style={{ color: 'var(--ab, #059669)' }} />
                  <p>
                    {isAr
                      ? '2. اختر «إضافة إلى الشاشة الرئيسية» ثم اضغط «إضافة».'
                      : '2. Scroll down, tap “Add to Home Screen”, then tap “Add”.'}
                  </p>
                </div>
                <p className="rounded-xl border border-white/10 px-3 py-2 text-xs opacity-75">
                  {isAr
                    ? 'بعد التثبيت سيفتح تنزيلاتي بملء الشاشة كالتطبيق الأصلي مع حفظ الإعدادات والسجل، وتُحفظ الملفات المحمّلة في تطبيق «الملفات».'
                    : 'Once added, it launches full-screen like a native app with saved settings and history. Downloads save to the Files app.'}
                </p>
              </div>

              <button
                type="button"
                onClick={() => setShowIOSGuide(false)}
                className="mt-4 w-full rounded-xl py-2.5 text-sm font-semibold text-white transition active:scale-[0.98]"
                style={{ backgroundColor: 'var(--ab, #059669)' }}
              >
                {isAr ? 'حسناً' : 'Got it'}
              </button>
            </div>
          </div>
        )}
      </>
    );
  }

  return null;
};
