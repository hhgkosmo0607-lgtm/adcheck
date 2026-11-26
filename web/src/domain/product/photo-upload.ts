/** 사진 올리기 규칙. 브라우저에서 읽기·그리기는 호출자가 맡는다. */
export const MAX_PHOTO_BYTES = 15 * 1024 * 1024;
export const PHOTO_UPLOAD_HINT = "JPEG·PNG·WebP, 한 장 15MB까지. 큰 사진은 자동으로 줄여서 올려요";

export function photoUploadSize(width: number, height: number) {
  const scale = Math.min(1, 2000 / Math.max(width, height));
  return { width: Math.max(1, Math.round(width * scale)), height: Math.max(1, Math.round(height * scale)) };
}

export function requirePhotoBytes(bytes: number) {
  if (bytes > MAX_PHOTO_BYTES) throw new Error("사진이 너무 커요. 한 장에 15MB까지 올릴 수 있어요");
}
