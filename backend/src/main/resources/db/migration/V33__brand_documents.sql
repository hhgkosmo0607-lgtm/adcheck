-- 자료 한꺼번에 넣기: 제품을 정하지 않고 브랜드에 올린 문서. 읽을 때 AI가 사실을 제품별로 나누고,
-- 이름이 같은 제품이 없으면 새 제품을 만든다. 그런 문서는 product_id가 비어 있다.

alter table product_documents alter column product_id drop not null;

create index product_documents_user_brand_inbox_idx on product_documents (user_id, brand_id, created_at desc) where product_id is null;

comment on table product_documents is '제품이나 브랜드에 올린 자료 문서(PDF·DOCX·PPTX·XLSX·TXT·MD)와 그 문서에서 사실을 뽑는 작업의 상태';
comment on column product_documents.product_id is '제품 ID (products.id), 제품 삭제 시 함께 삭제. 브랜드에 한꺼번에 올린 문서는 null (사실마다 제품이 따로 정해진다)';
comment on column product_documents.storage_path is '원본 파일의 저장 경로. 제품 문서 {userId}/products/{productId}/documents/{문서 ID}.{확장자}, 브랜드 문서 {userId}/brands/{brandId}/documents/{문서 ID}.{확장자}';
