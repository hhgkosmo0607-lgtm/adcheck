import type { useQuickAd } from "@/application/ad-create/use-quick-ad";
import { Spinner } from "@/ui/shared";
import { movePhoto } from "@/domain/product/photo-order";
import { useSortable } from "@/ui/shared/use-sortable";
import { PHOTO_UPLOAD_HINT } from "@/domain/product/photo-upload";

type Props = Pick<ReturnType<typeof useQuickAd>, "uploading" | "topicPhotos" | "setTopicPhotos" | "uploadTopic">;
/** 주제 사진 선택·제외·순서 표시. 업로드 흐름은 application에서 받는다. */
export function TopicPhotos({ uploading, topicPhotos, setTopicPhotos, uploadTopic }: Props) {
  const sortable = useSortable(topicPhotos, (from, to) => setTopicPhotos(prev => movePhoto(prev, from, to)));
  return <div className="mb-5 space-y-3">
              <p className="font-semibold">주제 사진 · 참고 이미지 (선택)</p>
              <input type="file" aria-label="주제 사진 올리기" accept="image/*" multiple disabled={uploading || topicPhotos.length >= 15}
                onChange={e => { void uploadTopic(e.target.files); e.target.value = ""; }} />
              <p className="text-xs text-muted">{PHOTO_UPLOAD_HINT}</p>
              {uploading && <Spinner small />}
              <div className="flex flex-wrap gap-2">{sortable.order.map(({ item: photo, i: original }, i) => <div key={photo.id} {...sortable.itemProps(i, original)}
                aria-label={`${i + 1}번째 주제 사진. 끌어서 순서를 바꾸세요`}
                className={`relative cursor-grab rounded-xl outline-none focus-visible:ring-2 focus-visible:ring-accent active:cursor-grabbing ${sortable.dragging === original ? "scale-95 opacity-60" : ""}`}>
                {/* eslint-disable-next-line @next/next/no-img-element -- 서명된 참고 이미지 */}
                <img src={photo.url} alt={photo.originalName ?? "주제 사진"} draggable={false} className="pointer-events-none h-24 w-24 rounded-xl object-cover" />
                <button type="button" aria-label={`${photo.originalName} 제외`} className="absolute right-1 top-1 rounded-full bg-ink px-2 text-white" onClick={() => setTopicPhotos(prev => prev.filter(x => x.id !== photo.id))}>×</button>
              </div>)}</div>
              {topicPhotos.length > 1 && <p className="text-xs text-muted">끌어서 순서를 바꾸세요. 이 순서대로 보내요.</p>}
            </div>;
}
