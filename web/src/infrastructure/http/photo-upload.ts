import { photoUploadSize, requirePhotoBytes } from "@/domain/product/photo-upload";

/** 긴 변 2000px까지만 줄인다. PNG는 투명도를 보존한다. */
export async function preparePhoto(file: File): Promise<File> {
  const url = URL.createObjectURL(file);
  try {
    const image = new Image();
    image.src = url;
    // 브라우저가 못 읽는 형식은 그대로 보내 서버가 형식 안내를 하게 둔다
    const decoded = await image.decode().then(() => true, () => false);
    if (!decoded) {
      requirePhotoBytes(file.size);
      return file;
    }
    const size = photoUploadSize(image.naturalWidth, image.naturalHeight);
    if (size.width === image.naturalWidth && size.height === image.naturalHeight) {
      requirePhotoBytes(file.size);
      return file;
    }
    const canvas = document.createElement("canvas");
    canvas.width = size.width;
    canvas.height = size.height;
    const context = canvas.getContext("2d");
    if (!context) throw new Error("사진을 줄이지 못했어요. 다른 사진을 골라 주세요");
    const type = file.type === "image/png" ? "image/png" : "image/jpeg";
    // JPEG에는 투명 배경이 없어 흰색으로 채운다.
    if (type === "image/jpeg") {
      context.fillStyle = "#fff";
      context.fillRect(0, 0, size.width, size.height);
    }
    context.drawImage(image, 0, 0, size.width, size.height);
    const blob = await new Promise<Blob>((resolve, reject) => canvas.toBlob(
      value => value ? resolve(value) : reject(new Error("사진을 줄이지 못했어요. 다른 사진을 골라 주세요")), type, 0.9,
    ));
    requirePhotoBytes(blob.size);
    return new File([blob], file.name.replace(/\.[^.]+$/, "") + (type === "image/png" ? ".png" : ".jpg"), { type });
  } finally {
    URL.revokeObjectURL(url);
  }
}
