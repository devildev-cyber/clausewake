import { useEffect, useRef } from 'react';
import { pageImage } from './api';
import type { Box, ContractDocument } from './types';
import { frames, target, type Mark } from './view';

interface Props {
  title: string;
  file: string;
  id: string;
  document: ContractDocument;
  mark: Mark | null;
}

export function Pages({ title, file, id, document, mark }: Props) {
  const scroller = useRef<HTMLDivElement>(null);

  useEffect(() => {
    const box = target(mark);
    const area = scroller.current;
    const page = box && area?.querySelector<HTMLElement>(`[data-page="${box.page}"]`);
    const size = box && document.pages[box.page - 1];
    if (!area || !page || !size) return;
    const top = page.offsetTop + (box.y / size.height) * page.offsetHeight;
    const calm = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
    area.scrollTo({ top: top - area.clientHeight * 0.35, behavior: calm ? 'auto' : 'smooth' });
  }, [mark, document]);

  return (
    <section className="document" aria-label={`${title} version`}>
      <h2>
        <span>{title}</span> {file}
        {!mark && <em>nothing to show for this finding</em>}
      </h2>
      <div className="scroller" ref={scroller} tabIndex={0}>
        {document.pages.map((size, i) => {
          const page = i + 1;
          const place = (b: Box, margin = 0) => ({
            left: `${((b.x - margin) / size.width) * 100}%`,
            top: `${((b.y - margin) / size.height) * 100}%`,
            width: `${((b.width + 2 * margin) / size.width) * 100}%`,
            height: `${((b.height + 2 * margin) / size.height) * 100}%`,
          });
          return (
            <div
              key={page}
              className="page"
              data-page={page}
              style={{ aspectRatio: `${size.width} / ${size.height}` }}
            >
              <span className="drawing">Drawing page {page}…</span>
              <img src={pageImage(id, page)} loading="lazy" alt={`Page ${page} of ${file}`} />
              {mark &&
                frames(mark.frame)
                  .filter((b) => b.page === page)
                  .map((b, k) => <i key={`f${k}`} className="frame" style={place(b, 4)} />)}
              {mark?.words
                .filter((b) => b.page === page)
                .map((b, k) => (
                  <i key={`w${k}`} className={`words ${mark.tone}`} style={place(b, 0.8)} />
                ))}
            </div>
          );
        })}
      </div>
    </section>
  );
}
