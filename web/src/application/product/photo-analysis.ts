import type { PhotoView } from "@/application/shared/types";

/** 분석 전 사진이 보일 때만 다시 읽는다. 화면을 떠나면 반환한 함수를 부른다. */
export function watchPhotoAnalysis(photos: PhotoView[], refresh: () => void) {
  if (!photos.some(photo => photo.analysisStatus === "PENDING")) return () => {};
  const timer = setInterval(refresh, 3000);
  return () => clearInterval(timer);
}
