import { cx } from "@/ui/shared";

/**
 * 광고 카드가 계속 흘러가는 띠 한 줄. 마우스를 올리면 멈춘다. 움직임 줄이기 설정이면 멈춰 있다.
 * 첫 화면에서 움직이며 들어오므로 늦게 불러오지 않는다 (빈 카드가 지나가지 않게).
 */
export function AdBelt({ images, reverse, seconds }: { images: string[]; reverse?: boolean; seconds: number }) {
  // 같은 목록을 두 번 이어 붙여야 끊김 없이 돈다
  const loop = [...images, ...images];
  return (
    <div className="belt overflow-hidden" aria-hidden="true">
      <div className={cx("belt-track", reverse && "reverse")} style={{ ["--belt-duration" as string]: `${seconds}s` }}>
        {loop.map((src, i) => (
          // eslint-disable-next-line @next/next/no-img-element -- 작은 정적 예시 이미지
          <img
            key={i}
            src={src}
            alt=""
            width={540}
            height={675}
            decoding="async"
            className="aspect-[4/5] w-44 shrink-0 rounded-2xl object-cover sm:w-52"
          />
        ))}
      </div>
    </div>
  );
}
