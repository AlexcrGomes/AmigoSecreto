import type { ForgotPasswordInput, LoginInput, RegisterInput } from '../lib/schemas';
import { apiFetch } from './client';

/** Schema `User` do contrato. */
export interface User {
  id: string;
  name: string;
  email: string;
}

export function getMe(): Promise<User> {
  return apiFetch<User>('/auth/me');
}

export function register(data: RegisterInput): Promise<User> {
  return apiFetch<User>('/auth/register', { method: 'POST', body: data });
}

export function login(data: LoginInput): Promise<User> {
  return apiFetch<User>('/auth/login', { method: 'POST', body: data });
}

export async function logout(): Promise<void> {
  await apiFetch('/auth/logout', { method: 'POST' });
}

/** Pede o link de redefinição; a resposta (202) é a mesma para qualquer e-mail válido. */
export async function forgotPassword(data: ForgotPasswordInput): Promise<void> {
  await apiFetch('/auth/password-reset/request', { method: 'POST', body: data });
}

/** Confere se o link ainda vale, sem consumi-lo. O token vai só no corpo. */
export async function checkResetToken(token: string): Promise<void> {
  await apiFetch('/auth/password-reset/check', { method: 'POST', body: { token } });
}

/** Define a nova senha com o link. O token vai só no corpo. */
export async function resetPassword(data: { token: string; password: string }): Promise<void> {
  await apiFetch('/auth/password-reset/confirm', { method: 'POST', body: data });
}
