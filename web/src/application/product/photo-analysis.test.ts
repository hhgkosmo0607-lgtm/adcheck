import { afterEach, expect, it, vi } from "vitest";
import { watchPhotoAnalysis } from "./photo-analysis";

afterEach(() => vi.useRealTimers());
it("분석 전 사진이 있을 때만 3초마다 읽고 화면을 떠나면 멈춘다", () => {
  vi.useFakeTimers();
  const refresh = vi.fn();
  const stop = watchPhotoAnalysis([{ analysisStatus: "PENDING" }], refresh);
  vi.advanceTimersByTime(6000);
  expect(refresh).toHaveBeenCalledTimes(2);
  stop();
  vi.advanceTimersByTime(6000);
  expect(refresh).toHaveBeenCalledTimes(2);
});
it("완료·사용자·옛 응답은 다시 읽지 않는다", () => {
  vi.useFakeTimers();
  const refresh = vi.fn();
  watchPhotoAnalysis([{ analysisStatus: "AI" }, { analysisStatus: "USER" }, {}], refresh)();
  vi.advanceTimersByTime(6000);
  expect(refresh).not.toHaveBeenCalled();
});
