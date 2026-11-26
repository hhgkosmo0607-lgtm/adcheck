import type { ProductRepository } from "./ports";

/** 세 장씩 올리고 선택한 순서로 붙인다. 일부 실패해도 진행 중인 요청을 모두 기다린다. */
export async function uploadPhotos(repository: ProductRepository, productId: string, files: File[], completed: () => void) {
  const ids: (string | undefined)[] = new Array(files.length);
  const errors: unknown[] = [];
  let next = 0;
  await Promise.all(Array.from({ length: Math.min(3, files.length) }, async () => {
    while (next < files.length) {
      const index = next++;
      try {
        ids[index] = (await repository.uploadPhoto(productId, files[index])).id;
      } catch (error) {
        errors.push(error);
      } finally {
        completed();
      }
    }
  }));
  const uploaded = ids.filter((id): id is string => !!id);
  if (uploaded.length) {
    const detail = await repository.get({ id: productId });
    const current = (detail.photos ?? []).flatMap(photo => photo.id ? [photo.id] : []);
    const kept = uploaded.filter(id => current.includes(id));
    await repository.reorderPhotos({ id: productId }, { photoIds: [...current.filter(id => !kept.includes(id)), ...kept] });
  }
  if (errors.length) throw errors[0];
}
