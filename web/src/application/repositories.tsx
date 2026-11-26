"use client";

import { createContext, useContext } from "react";
import type { BrandRepository } from "./brand/ports";
import type { ProductRepository } from "./product/ports";
import type { RequestRepository } from "./request/ports";
import type { ContentRepository } from "./content/ports";
import type { AccountRepository } from "./account/ports";
import type { GenreRepository } from "./genre/ports";
import type { PageRepository } from "./page/ports";

import type { PendingConsentStore } from "./auth/consent";
import type { BrowserFeatures } from "./shared/browser";

import type { PhotoColors } from "./shared/photo-colors";

export interface Repositories {
  pendingConsent: PendingConsentStore;
  browser: BrowserFeatures;
  photoColors: PhotoColors;
  brand: BrandRepository;
  product: ProductRepository;
  request: RequestRepository;
  content: ContentRepository;
  account: AccountRepository;
  genre: GenreRepository;
  page: PageRepository;
}

const RepositoriesContext = createContext<Repositories | null>(null);

export function RepositoriesProvider({ repositories, children }: { repositories: Repositories; children: React.ReactNode }) {
  return <RepositoriesContext.Provider value={repositories}>{children}</RepositoriesContext.Provider>;
}

export function useRepositories(): Repositories {
  const repositories = useContext(RepositoriesContext);
  if (!repositories) throw new Error("RepositoriesProvider 밖에서 useRepositories를 썼습니다");
  return repositories;
}
