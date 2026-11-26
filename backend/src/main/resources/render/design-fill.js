async (a) => {
  const P = [];
  const c = document.getElementById('canvas');
  for (const el of c.querySelectorAll('[data-slot]')) {
    const v = a.slots[el.dataset.slot];
    el.textContent = v == null ? '' : v;
  }
  // 장 번호는 넣지 않는다(인스타 자체 번호와 겹치고 순서를 바꾸면 틀린다). 예전에 저장한 디자인의 자리는 지운다
  for (const el of c.querySelectorAll('[data-fill="page"]')) el.remove();
  for (const el of c.querySelectorAll('[data-fill]')) {
    const v = a.fills[el.dataset.fill];
    el.textContent = v == null ? '' : v;
  }
  const put = (attr, url, what) => {
    for (const el of c.querySelectorAll('img[' + attr + ']')) {
      if (url) el.setAttribute('src', url);
      else { P.push('이 카드에는 ' + what + '이 없는데 ' + attr + ' 자리가 있습니다. 빼고 다시 짜세요'); el.remove(); }
    }
  };
  put('data-photo', a.photo, '사진');
  put('data-logo', a.logo, '로고');
  put('data-backdrop', a.backdrop, '배경 사진');
  await document.fonts.ready;
  await Promise.all([...document.images].map(i => i.decode().catch(() => null)));
  return P;
}
