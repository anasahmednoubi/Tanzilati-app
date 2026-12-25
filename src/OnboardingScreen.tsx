import React, { useEffect, useLayoutEffect, useRef, useState } from 'react';
import {
  ArrowLeft,
  ArrowRight,
  Check,
  Compass,
  Download,
  History,
  Link2,
  MessageCircle,
  Monitor,
  Moon,
  Play,
  Settings,
  ShieldCheck,
  SlidersHorizontal,
  Sun,
  Trash2,
  Volume2,
  X,
} from 'lucide-react';
import type { AppLang } from './i18n';

export type TourTabId = 'D' | 'S' | 'W' | 'H';

interface OnboardingScreenProps {
  step: number;
  lang: AppLang;
  theme: 'auto' | 'light' | 'dark';
  onStepChange: (nextStep: number) => void;
  onSwitchTab: (tab: TourTabId) => void;
  onResetSettingsSub: () => void;
  onClose: () => void;
  onLangChange: (nextLang: AppLang) => void;
  onThemeChange: (nextTheme: 'auto' | 'light' | 'dark', el?: HTMLElement | null) => void;
}

interface TourPoint {
  icon: 'link' | 'volume' | 'play' | 'trash' | 'shield' | 'sliders' | 'download';
  ar: string;
  en: string;
}

interface TourStepDef {
  id: string;
  tab: TourTabId;
  selector: string;
  fallbackSelector: string;
  labelAr: string;
  labelEn: string;
  titleAr: string;
  titleEn: string;
  summaryAr: string;
  summaryEn: string;
  points: TourPoint[];
  isDock?: boolean;
}

const TOUR_STEPS: TourStepDef[] = [
  {
    id: 'download',
    tab: 'D',
    selector: '#pD section.card',
    fallbackSelector: '#tD',
    labelAr: 'التحميل',
    labelEn: 'Download',
    titleAr: 'حمّل من أي منصة بثوانٍ',
    titleEn: 'Download from any platform',
    summaryAr: 'الصق الرابط أو شاركه لتظهر الصيغ والأحجام تلقائياً.',
    summaryEn: 'Paste or share any link to load formats and sizes instantly.',
    points: [
      {
        icon: 'volume',
        ar: 'صوت أصلي مضمون وصورة مصغرة مدمجة داخل الملف',
        en: 'Original audio preserved with embedded cover art',
      },
      {
        icon: 'sliders',
        ar: 'يتذكر آخر جودة اخترتها للفيديو والصوت منفصلتين',
        en: 'Remembers your last video and audio quality separately',
      },
    ],
  },
  {
    id: 'history',
    tab: 'S',
    selector: '#pS section.card',
    fallbackSelector: '#tS',
    labelAr: 'السجل',
    labelEn: 'History',
    titleAr: 'كل ملفاتك وروابطها في مكان واحد',
    titleEn: 'Files & links in one place',
    summaryAr: 'تابع التحميلات بالميجابايت وتحكّم في كل ملف سابق بسهولة.',
    summaryEn: 'Track live downloads in MB and manage every saved item.',
    points: [
      {
        icon: 'play',
        ar: 'اضغط على أي عنصر مكتمل لفتحه وتشغيله مباشرة',
        en: 'Tap any completed item to open and play immediately',
      },
      {
        icon: 'link',
        ar: 'انسخ الرابط، أعد التحميل بجودة أخرى، أو احذف العنصر',
        en: 'Copy source link, re-download another format, or delete',
      },
    ],
  },
  {
    id: 'statuses',
    tab: 'W',
    selector: '#pW .wa-head-card',
    fallbackSelector: '#tW',
    labelAr: 'واتساب',
    labelEn: 'Statuses',
    titleAr: 'احفظ حالات واتساب بضغطة واحدة',
    titleEn: 'Save WhatsApp statuses fast',
    summaryAr: 'استعرض الصور والفيديوهات واحفظها مباشرة في معرضك.',
    summaryEn: 'Browse status photos and videos and save to your gallery.',
    points: [
      {
        icon: 'download',
        ar: 'حفظ فردي سريع أو حفظ الكل دفعة واحدة',
        en: 'Save one item fast or batch-save everything at once',
      },
      {
        icon: 'shield',
        ar: 'خصوصية كاملة: تبقى جميع ملفاتك محلياً على جهازك',
        en: 'Full privacy: all files stay locally on your device',
      },
    ],
  },
  {
    id: 'settings',
    tab: 'H',
    selector: '#pH .card',
    fallbackSelector: '#tH',
    labelAr: 'الإعدادات',
    labelEn: 'Settings',
    titleAr: 'تحكّم كامل في تجربتك',
    titleEn: 'Tailored to your workflow',
    summaryAr: 'خصّص المظهر واللغة والألوان ومزامنة حسابك والتحديثات.',
    summaryEn: 'Customize theme, language, accent colors, sync, and updates.',
    points: [
      {
        icon: 'sliders',
        ar: 'يمكنك إعادة هذه الجولة في أي وقت من الإعدادات',
        en: 'Replay this guided walkthrough anytime from Settings',
      },
      {
        icon: 'download',
        ar: 'تحديثات التطبيق تُنزَّل وتُثبَّت مباشرة من الداخل',
        en: 'App updates download and install right inside the app',
      },
    ],
  },
  {
    id: 'dock',
    tab: 'D',
    selector: '#dock',
    fallbackSelector: '#nav',
    labelAr: 'التنقل',
    labelEn: 'Navigate',
    titleAr: 'جاهز للانطلاق',
    titleEn: 'Ready to launch',
    summaryAr: 'تنقّل من الشريط السفلي أو اسحب يميناً ويساراً في أي مكان.',
    summaryEn: 'Jump via the bottom dock or swipe left and right anywhere.',
    points: [],
    isDock: true,
  },
];

interface SpotRect {
  top: number;
  left: number;
  width: number;
  height: number;
}

const renderPointIcon = (name: TourPoint['icon']) => {
  switch (name) {
    case 'link':
      return <Link2 size={14} strokeWidth={2.2} />;
    case 'volume':
      return <Volume2 size={14} strokeWidth={2.2} />;
    case 'play':
      return <Play size={12} fill="currentColor" strokeWidth={2} />;
    case 'trash':
      return <Trash2 size={14} strokeWidth={2.2} />;
    case 'shield':
      return <ShieldCheck size={14} strokeWidth={2.2} />;
    case 'sliders':
      return <SlidersHorizontal size={14} strokeWidth={2.2} />;
    default:
      return <Download size={14} strokeWidth={2.2} />;
  }
};

const renderTabIcon = (tabId: TourTabId, isDockFlag?: boolean, size = 16) => {
  if (isDockFlag) return <Compass size={size} strokeWidth={2.2} />;
  if (tabId === 'D') return <Download size={size} strokeWidth={2.3} />;
  if (tabId === 'S') return <History size={size} strokeWidth={2.2} />;
  if (tabId === 'W') return <MessageCircle size={size} strokeWidth={2.2} />;
  return <Settings size={size} strokeWidth={2.2} />;
};

export const OnboardingScreen: React.FC<OnboardingScreenProps> = ({
  step,
  lang,
  theme,
  onStepChange,
  onSwitchTab,
  onResetSettingsSub,
  onClose,
  onLangChange,
  onThemeChange,
}) => {
  const isAr = lang === 'ar';
  const safeStep = Math.max(0, Math.min(TOUR_STEPS.length - 1, step));
  const current = TOUR_STEPS[safeStep];
  const isLast = safeStep === TOUR_STEPS.length - 1;

  const prevStepRef = useRef<number>(safeStep);
  const navDir: 'fwd' | 'bwd' = safeStep >= prevStepRef.current ? 'fwd' : 'bwd';

  const [spot, setSpot] = useState<SpotRect | null>(null);
  const [vw, setVw] = useState(() => (typeof window !== 'undefined' ? window.innerWidth : 390));
  const [vh, setVh] = useState(() => (typeof window !== 'undefined' ? window.innerHeight : 844));
  const touchStartRef = useRef<{ x: number; y: number } | null>(null);
  const cardRef = useRef<HTMLDivElement | null>(null);
  const [cardSize, setCardSize] = useState<{ w: number; h: number }>({ w: 368, h: 320 });

  useEffect(() => {
    prevStepRef.current = safeStep;
  }, [safeStep]);

  const measureTarget = () => {
    const winW = window.innerWidth;
    const winH = window.innerHeight;
    setVw(winW);
    setVh(winH);

    let el = document.querySelector(current.selector) as HTMLElement | null;
    if (!el) el = document.querySelector(current.fallbackSelector) as HTMLElement | null;
    if (!el) {
      setSpot(null);
      return;
    }

    const r = el.getBoundingClientRect();
    const pad = current.isDock ? 7 : 6;
    const left = Math.max(6, Math.min(winW - 46, r.left - pad));
    const top = Math.max(6, Math.min(winH - 46, r.top - pad));
    const width = Math.min(winW - left - 6, Math.max(44, r.width + pad * 2));
    const height = Math.min(winH - top - 6, Math.max(44, r.height + pad * 2));
    setSpot({ top, left, width, height });
  };

  useEffect(() => {
    onSwitchTab(current.tab);
    if (current.tab === 'H') {
      onResetSettingsSub();
    }
    if (!current.isDock) {
      const tScroll = window.setTimeout(() => {
        const el = document.querySelector(current.selector) as HTMLElement | null;
        if (el) {
          const r = el.getBoundingClientRect();
          if (r.top < 14 || r.bottom > window.innerHeight - 130) {
            el.scrollIntoView({ behavior: 'smooth', block: 'start' });
          }
        }
      }, 40);
      return () => window.clearTimeout(tScroll);
    }
  }, [safeStep]);

  useEffect(() => {
    const raf = window.requestAnimationFrame(measureTarget);
    const t1 = window.setTimeout(measureTarget, 90);
    const t2 = window.setTimeout(measureTarget, 260);
    const t3 = window.setTimeout(measureTarget, 480);

    const onResize = () => measureTarget();
    window.addEventListener('resize', onResize);
    window.addEventListener('scroll', onResize, true);
    return () => {
      window.cancelAnimationFrame(raf);
      window.clearTimeout(t1);
      window.clearTimeout(t2);
      window.clearTimeout(t3);
      window.removeEventListener('resize', onResize);
      window.removeEventListener('scroll', onResize, true);
    };
  }, [safeStep, lang, theme]);

  useLayoutEffect(() => {
    if (cardRef.current) {
      const rect = cardRef.current.getBoundingClientRect();
      setCardSize({ w: rect.width || 368, h: rect.height || 320 });
    }
  }, [safeStep, lang, theme, spot]);

  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') {
        onClose();
      } else if (e.key === 'ArrowRight') {
        const next = isAr ? safeStep - 1 : safeStep + 1;
        if (next >= TOUR_STEPS.length) onClose();
        else if (next >= 0) onStepChange(next);
      } else if (e.key === 'ArrowLeft') {
        const next = isAr ? safeStep + 1 : safeStep - 1;
        if (next >= TOUR_STEPS.length) onClose();
        else if (next >= 0) onStepChange(next);
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [safeStep, isAr, onClose, onStepChange]);

  const handleTouchStart = (e: React.TouchEvent) => {
    touchStartRef.current = { x: e.touches[0].clientX, y: e.touches[0].clientY };
  };

  const handleTouchEnd = (e: React.TouchEvent) => {
    if (!touchStartRef.current) return;
    const dx = e.changedTouches[0].clientX - touchStartRef.current.x;
    const dy = e.changedTouches[0].clientY - touchStartRef.current.y;
    touchStartRef.current = null;
    if (Math.abs(dx) < 44 || Math.abs(dx) < Math.abs(dy) * 1.25) return;
    const forward = isAr ? dx > 0 : dx < 0;
    if (forward) {
      if (safeStep < TOUR_STEPS.length - 1) onStepChange(safeStep + 1);
    } else if (safeStep > 0) {
      onStepChange(safeStep - 1);
    }
  };

  const effectiveW = Math.min(420, vw - 22);
  let cardLeft = Math.round((vw - effectiveW) / 2);
  let cardStyle: React.CSSProperties = { width: `${effectiveW}px`, left: `${cardLeft}px` };
  let arrowSide: 'top' | 'bottom' | 'none' = 'none';
  let arrowLeftInCard = effectiveW / 2;

  if (spot) {
    const centerX = spot.left + spot.width / 2;
    cardLeft = Math.round(Math.max(11, Math.min(vw - effectiveW - 11, centerX - effectiveW / 2)));
    arrowLeftInCard = Math.max(30, Math.min(effectiveW - 30, centerX - cardLeft));

    const gap = 16;
    const spaceBelow = vh - (spot.top + spot.height + gap);
    const spaceAbove = spot.top - gap;
    const preferAbove = current.isDock || (spaceBelow < cardSize.h + 14 && spaceAbove > spaceBelow);

    if (preferAbove) {
      const topPx = Math.round(Math.max(14, Math.min(vh - cardSize.h - 14, spot.top - gap - cardSize.h)));
      cardStyle = { width: `${effectiveW}px`, left: `${cardLeft}px`, top: `${topPx}px` };
      arrowSide = 'bottom';
    } else {
      const topPx = Math.round(Math.max(14, Math.min(vh - cardSize.h - 14, spot.top + spot.height + gap)));
      cardStyle = { width: `${effectiveW}px`, left: `${cardLeft}px`, top: `${topPx}px` };
      arrowSide = 'top';
    }
  } else {
    const fallbackTop = Math.round(Math.max(14, vh - cardSize.h - 92));
    cardStyle = { width: `${effectiveW}px`, left: `${cardLeft}px`, top: `${fallbackTop}px` };
  }

  const progressPct = ((safeStep + 1) / TOUR_STEPS.length) * 100;
  const langIdx = lang === 'ar' ? 0 : 1;
  const themeIdx = theme === 'auto' ? 0 : theme === 'light' ? 1 : 2;
  const enterClass =
    navDir === 'fwd'
      ? isAr
        ? 'tour-slide-rtl-fwd'
        : 'tour-slide-ltr-fwd'
      : isAr
        ? 'tour-slide-rtl-bwd'
        : 'tour-slide-ltr-bwd';

  return (
    <div
      className="tour-overlay"
      role="dialog"
      aria-modal="true"
      aria-label={isAr ? current.titleAr : current.titleEn}
      dir={isAr ? 'rtl' : 'ltr'}
    >
      {/* Gliding luminous spotlight cutout */}
      {spot ? (
        <div
          className="tour-spot-ring"
          style={{
            top: `${spot.top}px`,
            left: `${spot.left}px`,
            width: `${spot.width}px`,
            height: `${spot.height}px`,
            borderRadius: current.isDock ? '28px' : '24px',
          }}
          aria-hidden="true"
        />
      ) : (
        <div className="tour-fallback-dim" aria-hidden="true" />
      )}

      {/* Elevated glass coachmark sheet */}
      <div
        ref={cardRef}
        className="tour-card"
        style={cardStyle}
        onTouchStart={handleTouchStart}
        onTouchEnd={handleTouchEnd}
      >
        {arrowSide !== 'none' && (
          <span
            className={`tour-arrow ${arrowSide}`}
            style={{ left: `${arrowLeftInCard}px` }}
            aria-hidden="true"
          />
        )}

        {/* Hairline gradient progress rail */}
        <div className="tour-rail" aria-hidden="true">
          <div className="tour-rail-fill" style={{ transform: `scaleX(${progressPct / 100})` }} />
        </div>

        {/* Fluid sliding segmented tab stepper */}
        <div className="tour-tabs" role="tablist" aria-label={isAr ? 'أقسام الجولة' : 'Tour sections'}>
          <span
            className="tour-tabs-thumb"
            style={{
              width: `calc((100% - 8px) / ${TOUR_STEPS.length})`,
              transform: `translateX(${isAr ? -safeStep * 100 : safeStep * 100}%)`,
            }}
            aria-hidden="true"
          />
          {TOUR_STEPS.map((s, idx) => {
            const isActive = idx === safeStep;
            const isDone = idx < safeStep;
            return (
              <button
                key={s.id}
                type="button"
                role="tab"
                aria-selected={isActive}
                className={`tour-tab-btn ${isActive ? 'on' : isDone ? 'done' : ''}`}
                onClick={() => onStepChange(idx)}
              >
                <span className="tour-tab-ico" aria-hidden="true">
                  {renderTabIcon(s.tab, s.isDock, 15)}
                  {isDone && (
                    <span className="tour-tab-done-mark">
                      <Check size={8} strokeWidth={3.4} />
                    </span>
                  )}
                </span>
                <span className="tour-tab-lbl">{isAr ? s.labelAr : s.labelEn}</span>
              </button>
            );
          })}
        </div>

        {/* Directionally animated content */}
        <div className={`tour-body ${enterClass}`} key={safeStep}>
          <div className="tour-head">
            <div className="tour-ico" aria-hidden="true">
              {renderTabIcon(current.tab, current.isDock, 20)}
            </div>
            <div className="tour-head-text">
              <div className="tour-meta">
                <span>{isAr ? current.labelAr : current.labelEn}</span>
                <span aria-hidden="true">·</span>
                <span className="tour-num">
                  {safeStep + 1}/{TOUR_STEPS.length}
                </span>
              </div>
              <h3 className="tour-title">{isAr ? current.titleAr : current.titleEn}</h3>
            </div>
            <button
              type="button"
              className="tour-close-btn"
              onClick={onClose}
              aria-label={isAr ? 'إغلاق الجولة' : 'Close tour'}
              title={isAr ? 'إغلاق الجولة' : 'Close tour'}
            >
              <X size={16} strokeWidth={2.5} />
            </button>
          </div>

          <p className="tour-desc">{isAr ? current.summaryAr : current.summaryEn}</p>

          {current.points.length > 0 && (
            <ul className="tour-points">
              {current.points.map((pt, i) => (
                <li key={i} style={{ animationDelay: `${60 + i * 55}ms` }}>
                  <span className="tour-pt-ico" aria-hidden="true">
                    {renderPointIcon(pt.icon)}
                  </span>
                  <span>{isAr ? pt.ar : pt.en}</span>
                </li>
              ))}
            </ul>
          )}

          {isLast && (
            <>
              <div className="tour-swipe-cue" aria-hidden="true">
                <span className="tour-cue-arrow left">
                  <ArrowLeft size={14} strokeWidth={2.3} />
                </span>
                <span>{isAr ? 'اسحب يميناً أو يساراً للتنقل' : 'Swipe left or right to navigate'}</span>
                <span className="tour-cue-arrow right">
                  <ArrowRight size={14} strokeWidth={2.3} />
                </span>
              </div>

              <div className="tour-prefs">
                <div className="tour-pref-row">
                  <span className="tour-pref-label">{isAr ? 'اللغة' : 'Language'}</span>
                  <div className="tour-seg two" role="group" aria-label={isAr ? 'اللغة' : 'Language'}>
                    <span
                      className="tour-seg-thumb"
                      style={{
                        width: 'calc((100% - 6px) / 2)',
                        transform: `translateX(${isAr ? -langIdx * 100 : langIdx * 100}%)`,
                      }}
                      aria-hidden="true"
                    />
                    <button
                      type="button"
                      className={lang === 'ar' ? 'on' : ''}
                      onClick={() => onLangChange('ar')}
                    >
                      العربية
                    </button>
                    <button
                      type="button"
                      className={lang === 'en' ? 'on' : ''}
                      onClick={() => onLangChange('en')}
                    >
                      English
                    </button>
                  </div>
                </div>

                <div className="tour-pref-row">
                  <span className="tour-pref-label">{isAr ? 'المظهر' : 'Theme'}</span>
                  <div className="tour-seg three" role="group" aria-label={isAr ? 'المظهر' : 'Theme'}>
                    <span
                      className="tour-seg-thumb"
                      style={{
                        width: 'calc((100% - 6px) / 3)',
                        transform: `translateX(${isAr ? -themeIdx * 100 : themeIdx * 100}%)`,
                      }}
                      aria-hidden="true"
                    />
                    <button
                      type="button"
                      className={theme === 'auto' ? 'on' : ''}
                      onClick={(e) => onThemeChange('auto', e.currentTarget)}
                    >
                      <Monitor size={13} strokeWidth={2.2} />
                      <span>{isAr ? 'تلقائي' : 'Auto'}</span>
                    </button>
                    <button
                      type="button"
                      className={theme === 'light' ? 'on' : ''}
                      onClick={(e) => onThemeChange('light', e.currentTarget)}
                    >
                      <Sun size={13} strokeWidth={2.2} />
                      <span>{isAr ? 'فاتح' : 'Light'}</span>
                    </button>
                    <button
                      type="button"
                      className={theme === 'dark' ? 'on' : ''}
                      onClick={(e) => onThemeChange('dark', e.currentTarget)}
                    >
                      <Moon size={13} strokeWidth={2.2} />
                      <span>{isAr ? 'داكن' : 'Dark'}</span>
                    </button>
                  </div>
                </div>
              </div>
            </>
          )}
        </div>

        {/* Sculpted footer controls */}
        <div className="tour-foot">
          {safeStep > 0 ? (
            <button
              type="button"
              className="tour-back-btn"
              onClick={() => onStepChange(safeStep - 1)}
              aria-label={isAr ? 'السابق' : 'Back'}
            >
              {isAr ? (
                <ArrowRight size={18} strokeWidth={2.4} />
              ) : (
                <ArrowLeft size={18} strokeWidth={2.4} />
              )}
            </button>
          ) : (
            <button type="button" className="tour-skip-btn" onClick={onClose}>
              {isAr ? 'تخطي' : 'Skip'}
            </button>
          )}
          <button
            type="button"
            className={`tour-next-btn ${isLast ? 'is-final' : ''}`}
            key={`cta-${isLast ? 'end' : 'next'}`}
            onClick={() => (isLast ? onClose() : onStepChange(safeStep + 1))}
          >
            <span className="tour-next-label">
              {isLast
                ? isAr
                  ? 'ابدأ الاستخدام'
                  : 'Get Started'
                : isAr
                  ? 'التالي'
                  : 'Next'}
            </span>
            <span className="tour-next-ico" aria-hidden="true">
              {isLast ? (
                <Check size={18} strokeWidth={2.8} />
              ) : isAr ? (
                <ArrowLeft size={18} strokeWidth={2.5} />
              ) : (
                <ArrowRight size={18} strokeWidth={2.5} />
              )}
            </span>
          </button>
        </div>
      </div>
    </div>
  );
};
