"use client";

import { AuthProvider } from "@/application/auth/auth-provider";
import type { AuthGateway } from "@/application/auth/ports";
import { RepositoriesProvider, type Repositories } from "@/application/repositories";
import * as authGateway from "@/infrastructure/auth/auth";
import { brandRepository } from "@/infrastructure/brand/brand-repository";
import { productRepository } from "@/infrastructure/product/product-repository";
import { requestRepository } from "@/infrastructure/request/request-repository";
import { contentRepository } from "@/infrastructure/content/content-repository";
import { accountRepository } from "@/infrastructure/account/account-repository";
import { genreRepository } from "@/infrastructure/genre/genre-repository";
import { pageRepository } from "@/infrastructure/page/page-repository";

import * as photoColors from "@/infrastructure/browser/palette";

import { pendingConsent } from "@/infrastructure/auth/pending-consent";
import { browserFeatures } from "@/infrastructure/browser/browser";

const gateway: AuthGateway = authGateway;
const repositories: Repositories = {
  photoColors,
  pendingConsent,
  browser: browserFeatures,
  brand: brandRepository,
  product: productRepository,
  request: requestRepository,
  content: contentRepository,
  account: accountRepository,
  genre: genreRepository,
  page: pageRepository,
};

/** 바깥 구현은 이곳에서만 포트에 연결한다. */
export function Providers({ children }: { children: React.ReactNode }) {
  return (
    <RepositoriesProvider repositories={repositories}>
      <AuthProvider gateway={gateway}>{children}</AuthProvider>
    </RepositoriesProvider>
  );
}
