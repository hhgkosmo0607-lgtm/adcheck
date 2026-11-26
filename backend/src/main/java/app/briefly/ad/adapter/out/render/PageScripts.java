package app.briefly.ad.adapter.out.render;


/** 카드 페이지에서 부르는 스크립트: 읽기 기다리기, 글 자동 맞춤, 사진 칸 크기 재기·몫 바꾸기·자르기, 글 넘침 검사. 사진 색 뽑기는 {@link PhotoPalette} */
final class PageScripts {
	static final String READY = "() => document.fonts.ready.then(() => Promise.all([...document.images].map(i => i.decode().catch(() => null))))";
	/**
	 * 글 자동 맞춤: 넘치는 .fit 칸의 글자를 5%씩 줄인다. 제목은 원래 크기의 70%, 본문·부제는 LayoutSpec 최소 크기(그래도 넘치면 원래의 55%, 18px), 다른 글은 75%(24px 아래로는 안 줄임)까지.
	 * 안쪽 칸(제목)부터 맞춘 뒤 바깥 칸(글 칸 전체)을 맞춘다. 그래도 넘치면 OVERFLOW가 잡는다.
	 */
	static final String FIT = """
				() => {
				  const over = e => e.scrollHeight > e.clientHeight + 1 || e.scrollWidth > e.clientWidth + 1;
				  const texts = box => [box, ...box.querySelectorAll('*')]
				    .filter(n => [...n.childNodes].some(c => c.nodeType === 3 && c.textContent.trim()));
				  const size = n => parseFloat(getComputedStyle(n).fontSize);
				  const base = new Map();
				  for (const box of [...document.querySelectorAll('.fit')].reverse()) {
				    if (!over(box)) continue;
				    const items = texts(box);
				    items.forEach(n => base.has(n) || base.set(n, size(n)));
				    // 1차는 본문 최소 크기까지, 그래도 넘치면(혜택 조건처럼 긴 원문) 2차로 본문을 더 줄여 넘치지 않게 한다
				    let relaxed = false;
				    for (let step = 0; step < 24 && over(box); step++) {
				      if (step >= 12) relaxed = true;
				      let changed = false;
				      for (const n of items) {
				        const b = base.get(n), floor = parseFloat(getComputedStyle(n).getPropertyValue('--body-min'));
				        const min = n.matches('.body,.subtitle') ? (relaxed ? Math.max(18, b * 0.55) : Math.max(floor, b * 0.75))
				          : n.classList.contains('title') ? b * 0.7 : Math.min(b, Math.max(b * 0.75, 24));
				        const cur = size(n), next = Math.max(min, cur * 0.95);
				        if (next < cur - 0.1) { n.style.fontSize = next + 'px'; changed = true; }
				      }
				      if (!changed) { if (relaxed) break; relaxed = true; }
				    }
				  }
				}
				""";
	/** 카드의 큰 사진(꽉 채운 사진·나눈 사진 칸·혼합형·사진만 보이는 틀). 빈 곳을 채우는 흐린 복사본은 뺀다 */
	private static final String PHOTO = ":is(.photo, .area-shot, .mixed-photo, .minimal-image):not(.photo-fill)";
	/** 큰 사진의 칸 크기와 사진 원래 크기 [칸 가로, 칸 세로, 사진 가로, 사진 세로] */
	static final String PHOTO_SIZE = """
				() => {
				  const i = document.querySelector('%s');
				  return i ? [i.clientWidth, i.clientHeight, i.naturalWidth, i.naturalHeight] : null;
				}
				""".formatted(PageScripts.PHOTO);
	/**
	 * 그 사진을 칸에 넣는 방법 [object-fit, object-position]을 바꾼다. 사진 전체 보이기(contain)면
	 * 같은 사진을 흐리게 키운 복사본(.photo-fill)을 뒤에 깔아 빈 곳을 채운다 (검은 띠·빈 단색이 남지 않게)
	 */
	static final String PHOTO_FIT = """
				([fit, position]) => {
				  const i = document.querySelector('%s');
				  i.style.objectFit = fit;
				  i.style.objectPosition = position;
				  if (fit !== 'contain' || document.querySelector('.photo-fill')) return;
				  const fill = i.cloneNode();
				  fill.removeAttribute('style');
				  fill.classList.add('photo-fill');
				  i.before(fill);
				}
				""".formatted(PageScripts.PHOTO);
	/**
	 * 혼합형 장점 카드에서 사진이 칸보다 [ratio] 배 넘게 가로로 넓으면, 키워 좌우를 자르지 않고 사진 전체를 보이고(contain)
	 * 위아래 남는 곳은 같은 사진을 흐리게 키운 복사본(.photo-fill)으로 채운다. 글 맞춤·제품 쪽 자르기 뒤에 부른다
	 */
	static final String WIDE_FILL = """
				(ratio) => {
				  const i = document.querySelector('.card.mixed-benefit.with-photo .mixed-photo:not(.photo-fill)');
				  if (!i || !i.naturalWidth || !i.clientHeight) return false;
				  if (i.naturalWidth / i.naturalHeight <= (i.clientWidth / i.clientHeight) * ratio) return false;
				  i.style.objectFit = 'contain';
				  i.style.objectPosition = '50% 50%';
				  if (!document.querySelector('.photo-fill')) {
				    const fill = i.cloneNode();
				    fill.removeAttribute('style');
				    fill.classList.add('photo-fill');
				    i.before(fill);
				  }
				  return true;
				}
				""";
	/**
	 * 나눈 칸의 사진 몫(카드 비율)을 [least, most] 안에 두게 글 칸 몫(CSS 변수 --panel-min·--panel-max, 좌우 분할은 너비)을 바꾼다.
	 * 기본 몫은 card.css가 배치 규격(LayoutSpec)의 CSS 변수로 정한 값을 읽는다.
	 * least가 있으면 글 칸 최대를 1 - least로 낮추고, most가 1보다 작으면 글 칸 최소를 1 - most로 높인다 (글 칸 최대를 넘지 않게).
	 * 글 칸은 글 양에 맞춰 줄고 남은 자리를 사진 칸이 쓴다 (card.css). 글 맞춤(FIT) 전에 부른다
	 */
	static final String PHOTO_SHARE = """
				([least, most]) => {
				  const card = document.querySelector('.card.split');
				  if (!card || !card.querySelector('.area')) return;
				  const css = getComputedStyle(card), pct = v => (v * 100).toFixed(1) + '%';
				  let min = css.getPropertyValue('--panel-min').trim(), max = css.getPropertyValue('--panel-max').trim();
				  if (least > 0) { max = 'min(' + max + ', ' + pct(1 - least) + ')'; min = 'min(' + min + ', ' + max + ')'; }
				  if (most < 1) {
				    // 혼합형 장점의 넓은 사진은 확대 없는 높이를 우선해 글 칸 상한도 늘린다.
				    if (card.matches('.mixed-benefit')) max = 'max(' + max + ', ' + pct(1 - most) + ')';
				    min = 'min(' + max + ', max(' + min + ', ' + pct(1 - most) + '))';
				  }
				  card.style.setProperty('--panel-min', min);
				  card.style.setProperty('--panel-max', max);
				}
				""";
	/**
	 * 좌우로 나눈 글 칸(.card.split.side)을 줄바꿈된 글의 가장 긴 줄 폭 + 좌우 여백까지 좁힌다 (CSS 최소 몫 --panel-min 아래로는 안 줄어든다).
	 * CSS fit-content는 글이 한 번이라도 줄바꿈되면 칸을 최대로 두기 때문에 실제 줄 폭을 잰다. 줄바꿈은 그대로라 글이 넘치지 않는다. FIT 뒤에 부른다
	 */
	static final String HUG = """
				() => {
				  const panel = document.querySelector('.card.split.side .panel');
				  if (!panel) return;
				  const range = document.createRange(), walk = document.createTreeWalker(panel, NodeFilter.SHOW_TEXT);
				  let widest = 0;
				  while (walk.nextNode()) {
				    if (!walk.currentNode.textContent.trim()) continue;
				    range.selectNodeContents(walk.currentNode);
				    for (const r of range.getClientRects()) widest = Math.max(widest, r.width);
				  }
				  const css = getComputedStyle(panel), w = Math.ceil(widest + parseFloat(css.paddingLeft) + parseFloat(css.paddingRight) + 2);
				  if (widest > 0 && w < panel.offsetWidth) panel.style.width = w + 'px';
				}
				""";
	/** 사진 그늘·브랜드·단색 칸이 함께 쓰는 WCAG 계산. 색은 0~1 채널이다. */
	private static final String CONTRAST_FUNCTIONS = """
			const linear = x => x <= .04045 ? x/12.92 : ((x+.055)/1.055)**2.4;
			const luminance = c => .2126*linear(c[0])+.7152*linear(c[1])+.0722*linear(c[2]);
			const contrastRatio = (a,b) => (Math.max(luminance(a),luminance(b))+.05)/(Math.min(luminance(a),luminance(b))+.05);
			""";

	/** 단색 글 칸은 실제 배경과 글자색을 재서 대비를 보정하고 어두운 글의 그림자를 지운다. */
	static final String SOLID_CONTRAST = """
			() => {
			  const card = document.querySelector('.card');
			  if (!card || card.classList.contains('overlay-locked')) return;
			  const rgb = value => value.match(/[0-9.]+/g)?.map(Number);
			  {{contrast}}
			  const lum = c => luminance(c.slice(0,3).map(v=>v/255));
			  const contrast = (a,b) => (Math.max(lum(a),lum(b))+.05)/(Math.min(lum(a),lum(b))+.05);
			  for (const text of card.querySelectorAll('.panel *, .mixed-copy *')) {
			    if (![...text.childNodes].some(n => n.nodeType === 3 && n.textContent.trim())) continue;
			    let bg;
			    for (let n=text; n && n!==document.body; n=n.parentElement) {
			      const c=rgb(getComputedStyle(n).backgroundColor);
			      if (c && (c.length===3 || c[3]===1)) { bg=c; break; }
			    }
			    // 단색 칸의 글만 고친다. 사진 위 브랜드는 COVER_BRAND가 판단한다.
			    if (!bg) continue;
			    const css=getComputedStyle(text), fg=rgb(css.color);
			    const ratio=parseFloat(getComputedStyle(card).getPropertyValue('--text-contrast'));
			    text.style.opacity='1';
			    if (contrast(fg,bg)<ratio) {
			      text.style.color=contrast([0,0,0],bg)>contrast([255,255,255],bg) ? '#000' : '#fff';
			    }
			    if (lum(rgb(getComputedStyle(text).color)) < .5) text.style.textShadow='none';
			  }
			}
			""".replace("{{contrast}}", CONTRAST_FUNCTIONS);

	/** 자르기·글 맞춤 뒤 실제 글 자리의 사진 픽셀로 흰 글 대비를 맞춘다. */
	static final String CAPTION_CONTRAST = """
			() => {
			  const card = document.querySelector('.card.caption'), img = card?.querySelector('.photo'), veil = card?.querySelector('.veil');
			  if (!img || !veil || !img.naturalWidth || !img.naturalHeight) return null;
			  const css = getComputedStyle(card), max = parseFloat(css.getPropertyValue('--veil-limit')),
			    // 4px 간격으로 재므로 사이 픽셀까지 기준을 넘게 조금 여유를 둔다
			    base = parseFloat(css.getPropertyValue('--veil-base')), ratio = parseFloat(css.getPropertyValue('--caption-contrast')) * 1.05;
			  const box = img.getBoundingClientRect(), panel = card.querySelector('.panel').getBoundingClientRect();
			  const canvas = document.createElement('canvas'); canvas.width = box.width; canvas.height = box.height;
			  const g = canvas.getContext('2d', {willReadFrequently: true}), style = getComputedStyle(img);
			  const scale = style.objectFit === 'contain' ? Math.min(box.width/img.naturalWidth, box.height/img.naturalHeight) : Math.max(box.width/img.naturalWidth, box.height/img.naturalHeight);
			  const [px, py] = style.objectPosition.split(' ').map(v => parseFloat(v)/100);
			  const w = img.naturalWidth*scale, h = img.naturalHeight*scale;
			  g.fillStyle = '#fff'; g.fillRect(0,0,canvas.width,canvas.height);
			  g.drawImage(img, (box.width-w)*px, (box.height-h)*py, w,h);
			  const data = g.getImageData(0,0,canvas.width,canvas.height).data;
			  {{contrast}}
			  let alpha = base, needsShade = false;
			  const original = veil.getBoundingClientRect(), top = card.classList.contains('caption-top');
			  const middle = parseFloat(css.getPropertyValue('--veil-middle')), stop = parseFloat(css.getPropertyValue('--veil-stop'))/100;
			  for (const text of card.querySelectorAll('.panel > div')) {
			    const r = text.getBoundingClientRect(), opacity = parseFloat(getComputedStyle(text).opacity);
			    if (!text.textContent.trim()) continue;
			    for (let y = Math.max(0,Math.floor(r.top-box.top)); y < Math.min(canvas.height,r.bottom-box.top); y+=4)
			      for (let x = Math.max(0,Math.floor(r.left-box.left)); x < Math.min(canvas.width,r.right-box.left); x+=4) {
			        const i = (y*canvas.width+x)*4;
			        const contrast = a => {
			          const bg = [data[i],data[i+1],data[i+2]].map(v => v/255*(1-a));
			          return contrastRatio(bg.map(v => opacity+(1-opacity)*v), bg);
			        };
			        const fraction = top ? (original.bottom-box.top-y)/original.height : (y+box.top-original.top)/original.height;
			        const existing = fraction < stop ? middle*Math.max(0,fraction)/stop : middle+(base-middle)*Math.min(1,(fraction-stop)/(1-stop));
			        if (contrast(existing) < ratio) needsShade = true;
			        if (contrast(alpha) >= ratio) continue;
			        let lo = alpha, hi = max;
			        for (let n=0;n<12;n++) { const mid=(lo+hi)/2; if (contrast(mid)>=ratio) hi=mid; else lo=mid; }
			        alpha = hi;
			      }
			  }
			  if (needsShade) {
			    // 글 아래는 같은 농도로 지키고, 글이 끝난 쪽에서만 사진으로 부드럽게 잇는다.
			    const height = Math.min(box.height, panel.height / (1-stop));
			    veil.style.height = height + 'px';
			    veil.style.background = `linear-gradient(${top ? '0deg' : '180deg'}, transparent, rgba(0,0,0,${alpha}) ${stop*100}%, rgba(0,0,0,${alpha}))`;
			  }
			  return alpha;
			}
			""".replace("{{contrast}}", CONTRAST_FUNCTIONS);

	/** 모든 틀 표지의 실제 사진 자르기·제품 위치·글 자리 대비를 보고 색 또는 글 칸 이동을 한 곳에서 고른다. */
	static final String COVER_BRAND = """
			focus => {
			  const card = document.querySelector(':is(.mixed-cover,.cover):is(.with-photo,.split)'),
			    brand = card?.querySelector(':is(.mixed-brand,.cover-brand).on-photo'), img = card?.querySelector('{{photo}}');
			  if (!brand || !img?.naturalWidth) return null;
			  const move = () => {
			    brand.classList.replace('on-photo', 'in-band'); brand.style.removeProperty('color');
			    card.querySelector(':is(.mixed-copy,.panel)').prepend(brand); return 'in-band';
			  };
			  const box = img.getBoundingClientRect(), r = brand.getBoundingClientRect(), style = getComputedStyle(img);
			  const scale = style.objectFit === 'contain' ? Math.min(box.width/img.naturalWidth,box.height/img.naturalHeight)
			    : Math.max(box.width/img.naturalWidth,box.height/img.naturalHeight);
			  const w = img.naturalWidth*scale, h = img.naturalHeight*scale;
			  const pos = style.objectPosition.split(' ');
			  const offset = (v, free) => v.endsWith('%') ? free*parseFloat(v)/100 : parseFloat(v);
			  const left = box.left+offset(pos[0],box.width-w), top = box.top+offset(pos[1],box.height-h);
			  if (focus && r.right > left+focus[0]*w && r.left < left+(focus[0]+focus[2])*w
			      && r.bottom > top+focus[1]*h && r.top < top+(focus[1]+focus[3])*h) return move();
			  const canvas = document.createElement('canvas'); canvas.width = box.width; canvas.height = box.height;
			  const g = canvas.getContext('2d', {willReadFrequently:true});
			  g.fillStyle = getComputedStyle(card).backgroundColor; g.fillRect(0,0,canvas.width,canvas.height);
			  g.drawImage(img,left-box.left,top-box.top,w,h);
			  let data;
			  try { data = g.getImageData(0,0,canvas.width,canvas.height).data; } catch { return move(); }
			  {{contrast}}
			  const lum = rgb => luminance(rgb.map(v=>v/255));
			  const css = getComputedStyle(card), fg = css.getPropertyValue('--light-fg').trim();
			  brand.style.color = fg;
			  const rgb = getComputedStyle(brand).color.match(/[0-9.]+/g).slice(0,3).map(Number);
			  const candidates = [{color:'#fff', l:1, min:Infinity}, {color:fg, l:lum(rgb), min:Infinity}];
			  for (let y=Math.max(0,Math.floor(r.top-box.top)); y<Math.min(canvas.height,r.bottom-box.top); y+=4)
			    for (let x=Math.max(0,Math.floor(r.left-box.left)); x<Math.min(canvas.width,r.right-box.left); x+=4) {
			      const i=(y*canvas.width+x)*4, l=lum([data[i],data[i+1],data[i+2]]);
			      for (const c of candidates) c.min=Math.min(c.min,(Math.max(c.l,l)+.05)/(Math.min(c.l,l)+.05));
			    }
			  candidates.sort((a,b)=>b.min-a.min);
			  if (candidates[0].min < parseFloat(css.getPropertyValue('--text-contrast'))) return move();
			  brand.style.color=candidates[0].color; return 'on-photo';
			}
			""".replace("{{photo}}", PHOTO).replace("{{contrast}}", CONTRAST_FUNCTIONS);

	static final String OVERFLOW = """
				() => [...document.querySelectorAll('.fit')]
				  .filter(e => e.scrollHeight > e.clientHeight + 1 || e.scrollWidth > e.clientWidth + 1)
				  .map(e => e.className + ': ' + e.textContent.slice(0, 30))
				""";
}
