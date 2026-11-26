export type Session = { token: string; email: string };

/** 로그인 기술과 저장 위치를 감춘다. */
export interface AuthGateway {
  readonly authMode: "supabase" | "dev";
  getSession(): Promise<Session | null>;
  refreshSession(): Promise<boolean>;
  signIn(email: string, password: string): Promise<void>;
  signUp(email: string, password: string): Promise<boolean>;
  signOut(): Promise<void>;
  rememberLogin(): boolean;
  setRememberLogin(on: boolean): void;
  savedEmail(): string;
  setSavedEmail(email: string | null): void;
}
