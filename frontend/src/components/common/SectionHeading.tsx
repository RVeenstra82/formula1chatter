import React from 'react';

interface SectionHeadingProps {
  title: string;
  /** Optional lighter sub-label shown next to the title. */
  subtitle?: string;
  /** Optional right-aligned content, e.g. a "view all" link. */
  action?: React.ReactNode;
  className?: string;
}

/**
 * Section header in F1 broadcast style: slanted red marks, condensed uppercase title.
 */
const SectionHeading: React.FC<SectionHeadingProps> = ({
  title,
  subtitle,
  action,
  className = '',
}) => (
  <div className={`flex items-center justify-between gap-4 mb-3 ${className}`}>
    <h2 className="flex items-baseline gap-2.5 min-w-0">
      <span aria-hidden="true" className="section-mark self-center flex-shrink-0" />
      <span className="text-base sm:text-lg font-bold uppercase tracking-f1 text-white truncate">
        {title}
      </span>
      {subtitle && (
        <span className="hidden sm:inline text-sm text-slate-500 font-body truncate">
          {subtitle}
        </span>
      )}
    </h2>
    {action && <div className="flex-shrink-0">{action}</div>}
  </div>
);

export default SectionHeading;
