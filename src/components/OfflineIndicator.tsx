import React, { useEffect, useState } from 'react';
import { WifiOff } from 'lucide-react';

interface OfflineIndicatorProps {
  lang: 'ar' | 'en';
}

export const OfflineIndicator: React.FC<OfflineIndicatorProps> = ({ lang }) => {
  const [isOnline, setIsOnline] = useState(
    typeof navigator !== 'undefined' ? navigator.onLine : true
  );

  useEffect(() => {
    const handleOnline = () => setIsOnline(true);
    const handleOffline = () => setIsOnline(false);

    window.addEventListener('online', handleOnline);
    window.addEventListener('offline', handleOffline);

    return () => {
      window.removeEventListener('online', handleOnline);
      window.removeEventListener('offline', handleOffline);
    };
  }, []);

  if (isOnline) return null;

  return (
    <div
      className="fixed bottom-24 left-1/2 z-[1150] flex -translate-x-1/2 items-center gap-2 rounded-xl border border-amber-400/30 bg-amber-600/95 px-3.5 py-2 text-xs font-semibold text-white shadow-lg backdrop-blur-sm"
      role="status"
    >
      <WifiOff size={14} strokeWidth={2.4} />
      <span>
        {lang === 'ar'
          ? 'لا يوجد اتصال بالإنترنت — وضع عدم الاتصال'
          : 'No internet connection — Offline mode'}
      </span>
    </div>
  );
};
