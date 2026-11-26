import { api, unwrap } from "../http/api";
import type { GenreRepository } from "@/application/genre/ports";

export const genreRepository: GenreRepository = {
  list: () => unwrap(api.GET("/api/genres")),
};
