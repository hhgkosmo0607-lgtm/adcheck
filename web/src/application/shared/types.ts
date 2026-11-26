import type { components } from "@/api/schema";

// 백엔드 자바 클래스에서 자동 생성된 타입 (npm run gen:api)
type S = components["schemas"];
export type Brand = S["Brand"];
export type BrandInput = S["BrandInput"];
export type BrandDetail = S["BrandDetail"];
export type BrandFact = S["BrandFact"];
export type ProductSummary = S["ProductSummary"];
export type ProductDetail = S["ProductDetail"];
export type PhotoView = S["PhotoView"];
export type Goal = NonNullable<S["CreateRequest"]["goal"]>;
export type Genre = NonNullable<S["CreateRequest"]["genre"]>;
export type Template = NonNullable<S["CreateRequest"]["template"]>;
export type PhotoKind = NonNullable<PhotoView["kind"]>;
export type BriefDraft = S["BriefDraft"];
export type BriefQuestion = S["BriefQuestion"];
export type RequestView = S["RequestView"];
export type RequestSummary = S["RequestSummary"];
export type ContentView = S["ContentView"];
export type VersionSummary = S["VersionSummary"];
export type CardView = S["CardView"];
export type PhotoChoice = S["PhotoChoiceView"];
export type ReviewRound = S["ReviewRound"];
export type Problem = S["Problem"];
export type IgAccountView = S["IgAccountView"];
export type PostView = S["PostView"];

export type BriefField = NonNullable<BriefQuestion["field"]>;
