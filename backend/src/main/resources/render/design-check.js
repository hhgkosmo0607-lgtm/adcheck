(a) => {
  const P = [];
  const c = document.getElementById('canvas');
  const cr = c.getBoundingClientRect();
  const M = a.margin;
  const label = el => el.dataset.slot ? "'" + el.dataset.slot + "' 칸" : "'" + el.dataset.fill + "' 자리";
  for (const name of a.required) {
    const n = c.querySelectorAll('[data-slot="' + name + '"]').length;
    if (n === 0) P.push("'" + name + "' 칸(data-slot=\"" + name + "\")이 없습니다. 이 문장은 반드시 들어가야 합니다");
    if (n > 1) P.push("'" + name + "' 칸이 " + n + "개입니다. 하나만 둡니다");
  }
  for (const name of a.requiredFills) {
    if (!c.querySelector('[data-fill="' + name + '"]')) P.push("'" + name + "' 자리(data-fill=\"" + name + "\")가 없습니다. 이 카드에는 반드시 넣습니다");
  }
  for (const el of c.querySelectorAll('[data-slot]')) {
    if (!a.slots.includes(el.dataset.slot)) P.push("이 카드에는 '" + el.dataset.slot + "' 칸이 없습니다");
  }
  for (const el of c.querySelectorAll('[data-fill]')) {
    if (!a.fills.includes(el.dataset.fill)) P.push("'" + el.dataset.fill + "'은(는) 이 카드에서 쓸 수 없는 자리입니다");
  }
  const w = document.createTreeWalker(c, NodeFilter.SHOW_TEXT);
  for (let n; (n = w.nextNode());) {
    const t = n.textContent.trim();
    if (!t || n.parentElement.closest('[data-slot],[data-fill]')) continue;
    P.push('직접 쓴 글자 "' + t.slice(0, 20) + '"가 있습니다. 글자는 data-slot·data-fill 자리에만 들어갑니다');
  }
  for (const el of c.querySelectorAll('*')) {
    for (const ps of ['::before', '::after']) {
      const v = getComputedStyle(el, ps).content;
      if (v && v !== 'none' && v !== 'normal' && v !== '""') {
        P.push('CSS content로 글자를 넣었습니다 (' + v.slice(0, 20) + '). 장식은 content: "" 만 씁니다');
      }
    }
  }
  const texts = [...c.querySelectorAll('[data-slot],[data-fill]')].filter(e => e.textContent.trim());
  const rects = [];
  // 글자와 바탕의 색 차이 (WCAG 대비). 사진·배경 사진·그러데이션 위의 글은 바탕 색을 알 수 없어 보지 않는다
  const rgb = v => { const m = /rgba?\(([\d.]+),\s*([\d.]+),\s*([\d.]+)(?:,\s*([\d.]+))?/.exec(v || ''); return m ? [+m[1], +m[2], +m[3], m[4] === undefined ? 1 : +m[4]] : null; };
  const lum = ([r, g, b]) => [r, g, b].map(x => { x /= 255; return x <= 0.03928 ? x / 12.92 : ((x + 0.055) / 1.055) ** 2.4; })
    .reduce((sum, x, i) => sum + x * [0.2126, 0.7152, 0.0722][i], 0);
  const pictures = [...c.querySelectorAll('img, [data-photo], [data-backdrop]')].map(e => e.getBoundingClientRect());
  const backdrop = el => {
    for (let p = el; p; p = p.parentElement) {
      const ps = getComputedStyle(p);
      if (ps.backgroundImage && ps.backgroundImage !== 'none') return null;
      const bg = rgb(ps.backgroundColor);
      if (bg && bg[3] >= 0.5) return bg;
      if (p === document.body) break;
    }
    return [255, 255, 255, 1];
  };
  const contrast = (el, s, r) => {
    if (pictures.some(pr => r.left < pr.right && pr.left < r.right && r.top < pr.bottom && pr.top < r.bottom)) return null;
    const fg = rgb(s.color), bg = backdrop(el);
    if (!fg || !bg) return null;
    const mixed = fg.slice(0, 3).map((x, i) => x * fg[3] + bg[i] * (1 - fg[3]));
    const [hi, lo] = [lum(mixed), lum(bg)].sort((x, y) => y - x);
    return (hi + 0.05) / (lo + 0.05);
  };
  for (const el of texts) {
    const r = el.getBoundingClientRect();
    const s = getComputedStyle(el);
    // 브랜드명·장 번호·순번은 흐리게 두는 것도 디자인이다. 문장과 제품명·가격만 또렷해야 한다
    const faintOk = ['brand', 'num'].includes(el.dataset.fill);
    if (r.width < 1 || r.height < 1 || s.visibility !== 'visible' || (!faintOk && parseFloat(s.opacity) < 0.9)) {
      P.push(label(el) + '이 보이지 않습니다');
      continue;
    }
    rects.push([el, r]);
    const ratio = faintOk ? null : contrast(el, s, r);
    if (ratio !== null && ratio < a.minContrast) {
      P.push(label(el) + ' 글자색이 바탕색과 너무 비슷합니다 (대비 ' + ratio.toFixed(1) + ':1, 최소 ' + a.minContrast + ':1). 글자를 바탕보다 훨씬 진하게(또는 밝게) 하세요');
    }
    if (r.left < cr.left + M || r.top < cr.top + M || r.right > cr.right - M || r.bottom > cr.bottom - M) {
      P.push(label(el) + '이 카드 가장자리 ' + M + 'px 안쪽을 벗어납니다');
    }
    // 높이를 고정한 상자가 글보다 작은지: 높이를 풀었을 때 더 커지면 넘친 것.
    // (scrollHeight로 보면 행간을 좁힌 큰 제목의 글자 획이 몇 px 삐져나온 것까지 넘침으로 잡힌다)
    const saved = el.style.cssText;
    el.style.setProperty('height', 'auto', 'important');
    el.style.setProperty('max-height', 'none', 'important');
    const natural = el.getBoundingClientRect().height;
    el.style.cssText = saved;
    if (natural > r.height + 2 || el.scrollWidth > el.clientWidth + 2) {
      P.push(label(el) + ' 글자가 칸을 넘칩니다. 칸을 키우거나 글자를 줄이세요');
    }
    for (let p = el.parentElement; p && p !== document.body; p = p.parentElement) {
      const ps = getComputedStyle(p);
      if (ps.overflowX === 'visible' && ps.overflowY === 'visible') continue;
      const pr = p.getBoundingClientRect();
      if (r.left < pr.left - 1 || r.top < pr.top - 1 || r.right > pr.right + 1 || r.bottom > pr.bottom + 1) {
        P.push(label(el) + '이 감싼 상자에 잘립니다');
        break;
      }
    }
    const min = el.dataset.slot === 'title' ? a.minTitle : el.dataset.slot ? a.minText : a.minFill;
    const fs = parseFloat(s.fontSize);
    if (fs < min) P.push(label(el) + ' 글자 크기 ' + Math.round(fs) + 'px는 너무 작습니다 (최소 ' + min + 'px)');
  }
  const hit = (x, y) => x.left < y.right - 2 && y.left < x.right - 2 && x.top < y.bottom - 2 && y.top < x.bottom - 2;
  for (let i = 0; i < rects.length; i++) {
    for (let j = i + 1; j < rects.length; j++) {
      const [e1, r1] = rects[i], [e2, r2] = rects[j];
      if (e1.contains(e2) || e2.contains(e1)) continue;
      if (hit(r1, r2)) P.push(label(e1) + '과 ' + label(e2) + '이 겹칩니다');
    }
  }
  // 사진 카드: 사진이 카드의 photoMin 이상을 차지해야 한다 (사진을 작게 넣고 색 면을 넓게 쓰지 않게)
  if (a.photoMin > 0) {
    let best = 0;
    for (const el of c.querySelectorAll('*')) {
      const bgi = getComputedStyle(el).backgroundImage || '';
      if (!el.matches('img[data-photo]') && !(a.photoPath && bgi.includes(a.photoPath))) continue;
      const r = el.getBoundingClientRect();
      const w = Math.max(0, Math.min(r.right, cr.right) - Math.max(r.left, cr.left));
      const h = Math.max(0, Math.min(r.bottom, cr.bottom) - Math.max(r.top, cr.top));
      best = Math.max(best, (w * h) / (cr.width * cr.height));
    }
    if (best < a.photoMin) {
      P.push('사진이 카드의 ' + Math.round(best * 100) + '%만 차지합니다. 사진을 카드의 ' + Math.round(a.photoMin * 100)
        + (a.creativeLayout ? '% 이상 확보하고 글과 분리합니다' : '% 이상(되도록 카드 전체)으로 크게 깔고, 글은 색 상자 없이 사진 위에 올립니다'));
    }
  }
  if (a.creativeLayout) {
    const images = [...c.querySelectorAll('img[data-photo]')].filter(el => el.getBoundingClientRect().width > 0);
    if (!images.length) P.push('선택한 광고 방향에는 실제 사진을 img[data-photo]로 넣어야 합니다');
    for (const img of images) {
      const ir = img.getBoundingClientRect();
      for (const [el, r] of rects) {
        if (a.creativeLayout === 'PHOTO_FIRST' && r.top < ir.bottom - 2) P.push('사진 우선 배치에서는 글을 사진 아래로 옮겨주세요');
        if (a.creativeLayout === 'COPY_FIRST' && r.bottom > ir.top + 2) P.push('내용 우선 배치에서는 글을 사진 위쪽의 별도 칸으로 옮겨주세요');
      }
    }
  }
  // 사진 요소: img[data-photo] 또는 이 카드 사진을 배경으로 쓴 요소
  const photoEls = [...c.querySelectorAll('*')].filter(el => el.matches('img[data-photo]')
    || (a.photoPath && (getComputedStyle(el).backgroundImage || '').includes(a.photoPath)));
  // 사진은 비율이 달라도 빈 띠 없이 꽉 채워 자른다. 화면 캡처·누끼만 통째로
  if (!a.photoWhole) {
    for (const el of photoEls) {
      const s = getComputedStyle(el);
      const fit = el.tagName === 'IMG' ? s.objectFit : '';
      if (['contain', 'scale-down', 'none'].includes(fit) || /contain/.test(s.backgroundSize)) {
        P.push('사진 둘레에 빈 띠가 생깁니다. 사진 비율이 카드와 달라도 object-fit: cover(배경이면 background-size: cover)로 꽉 채워 자릅니다');
      }
    }
  }
  // 사진을 어둡게 하지 않는다 (그늘·밝기 낮추기·반투명 검은 덮개). 구매 안내·혜택 조건 카드만 예외
  if (!a.darkenOk && photoEls.length) {
    const dim = v => [...(v || '').matchAll(/brightness\(([\d.]+)(%?)\)/g)].some(m => +m[1] / (m[2] ? 100 : 1) < 0.95);
    for (const el of photoEls) {
      for (let p = el; p && p !== c.parentElement; p = p.parentElement) {
        if (dim(getComputedStyle(p).filter)) P.push('사진 밝기를 낮췄습니다 (filter: brightness). 사진은 원래 밝기 그대로 둡니다');
      }
    }
    const area = r => Math.max(0, r.width) * Math.max(0, r.height);
    const inter = (r, pr) => ({ left: Math.max(r.left, pr.left, cr.left), right: Math.min(r.right, pr.right, cr.right),
      top: Math.max(r.top, pr.top, cr.top), bottom: Math.min(r.bottom, pr.bottom, cr.bottom) });
    const size = i => area({ width: i.right - i.left, height: i.bottom - i.top }) / area(cr);
    // 사진보다 위에 그려지는지: 그 자리의 겹친 순서로 보고, 클릭이 안 되는 요소는 문서 순서로 본다 (사진을 감싼 상자의 배경은 사진 뒤)
    const above = (el, photo, i) => {
      if (el.contains(photo)) return false;
      const stack = document.elementsFromPoint((i.left + i.right) / 2, (i.top + i.bottom) / 2);
      const o = stack.indexOf(el), q = stack.indexOf(photo);
      if (o >= 0 && q >= 0) return o < q;
      return !!(photo.compareDocumentPosition(el) & Node.DOCUMENT_POSITION_FOLLOWING);
    };
    const covered = (el, pseudo) => {
      const r = el.getBoundingClientRect();
      let best = 0;
      for (const photo of photoEls) {
        const i = inter(r, photo.getBoundingClientRect());
        if (size(i) <= 0) continue;
        const over = pseudo ? (pseudo === '::after' || !el.contains(photo)) && (el.contains(photo) || above(el, photo, i)) : above(el, photo, i);
        if (over) best = Math.max(best, size(i));
      }
      return best;
    };
    const colors = v => [...(v || '').matchAll(/rgba?\([^)]*\)/g)].map(m => rgb(m[0])).filter(Boolean);
    const darkShade = s => {
      const op = parseFloat(s.opacity);
      const dark = col => lum(col) < 0.18 && col[3] * op >= 0.15;
      const grad = /gradient/.test(s.backgroundImage || '') && colors(s.backgroundImage).some(dark);
      const bg = rgb(s.backgroundColor);
      return grad || (bg && dark(bg) && bg[3] * op < 0.98);
    };
    const warn = where => P.push('사진 위를 어두운 그늘·반투명 덮개로 덮었습니다' + where
      + '. 구매 안내·혜택 카드가 아니면 사진은 그대로 두고 글자 그림자·외곽선·글 상자로 글이 읽히게 합니다');
    for (const el of c.querySelectorAll('*')) {
      if (photoEls.includes(el)) continue;
      // 글이 든 작은 글 상자는 괜찮다. 글 없는 덮개, 또는 카드 절반 가까이를 덮는 큰 반투명 면은 사진을 어둡게 한다
      const min = el.textContent.trim() ? 0.45 : 0.1;
      if (darkShade(getComputedStyle(el)) && covered(el) >= min) warn('');
      for (const ps of ['::before', '::after']) {
        const s = getComputedStyle(el, ps);
        if (s.content === 'none' || s.content === 'normal') continue;
        if (darkShade(s) && covered(el, ps) >= 0.1) warn(' (' + ps + ')');
      }
    }
  }
  if (a.screens) {
    for (const img of c.querySelectorAll('img[data-photo]')) {
      const ir = img.getBoundingClientRect();
      for (const [el, r] of rects) {
        if (hit(r, ir)) P.push(label(el) + '이 사진(화면 캡처) 위에 올라갑니다. 이 광고는 사진과 글 칸을 나눠야 합니다');
      }
    }
  }
  return [...new Set(P)];
}
