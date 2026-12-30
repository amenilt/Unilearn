import { Injectable, signal } from '@angular/core';

/**
 * Connexion avec Keycloak (realm "unilearn", client public "unilearn-front").
 * On envoie identifiant + mot de passe au point d'acces "token" de Keycloak (flux Direct Access Grants)
 * et on recoit un jeton JWT. Ce jeton est ensuite ajoute a chaque appel vers la Gateway.
 */
@Injectable({ providedIn: 'root' })
export class AuthService {
  // Keycloak est publie sur le port 8180 de la machine (navigateur -> Keycloak)
  readonly tokenUrl = `${location.protocol}//${location.hostname}:8180/realms/unilearn/protocol/openid-connect/token`;

  readonly token = signal<string | null>(this.load());
  readonly username = signal<string>('');
  readonly roles = signal<string[]>([]);

  constructor() {
    this.decode(this.token());
  }

  async login(username: string, password: string): Promise<void> {
    const body = new URLSearchParams({ grant_type: 'password', client_id: 'unilearn-front', username, password });
    const res = await fetch(this.tokenUrl, {
      method: 'POST',
      headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
      body,
    });
    if (!res.ok) {
      throw new Error(res.status === 401 ? 'Identifiant ou mot de passe incorrect' : `Keycloak a repondu ${res.status}`);
    }
    const json = await res.json();
    this.token.set(json.access_token);
    this.decode(json.access_token);
    try { localStorage.setItem('unilearn-token', json.access_token); } catch { /* stockage indisponible */ }
  }

  logout(): void {
    this.token.set(null);
    this.username.set('');
    this.roles.set([]);
    try { localStorage.removeItem('unilearn-token'); } catch { /* rien */ }
  }

  hasRole(role: string): boolean {
    return this.roles().includes(role);
  }

  private decode(token: string | null): void {
    if (!token) return;
    try {
      const payload = JSON.parse(atob(token.split('.')[1].replace(/-/g, '+').replace(/_/g, '/')));
      if (payload.exp * 1000 < Date.now()) { this.logout(); return; }
      this.username.set(payload.preferred_username);
      this.roles.set(payload.realm_access?.roles ?? []);
    } catch {
      this.logout();
    }
  }

  private load(): string | null {
    try { return localStorage.getItem('unilearn-token'); } catch { return null; }
  }
}
