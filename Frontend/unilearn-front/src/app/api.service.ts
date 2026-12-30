import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';

/**
 * Tous les appels passent par la Gateway : le front appelle /api/... sur sa propre origine,
 * et le serveur Nginx du conteneur front redirige /api vers la Gateway (http://gateway:8090).
 * Le front ne connait AUCUNE adresse de microservice.
 */
@Injectable({ providedIn: 'root' })
export class ApiService {
  private http = inject(HttpClient);

  // MS1 Cours (via Gateway)
  courses() { return this.http.get<any[]>('/api/courses'); }

  // MS3 Reclamations (via Gateway)
  claims(studentId?: string) {
    return this.http.get<any[]>('/api/claims', { params: studentId ? { studentId } : {} });
  }
  createClaim(body: any) { return this.http.post<any>('/api/claims', body); }
  changeStatus(id: number, status: string) { return this.http.patch<any>(`/api/claims/${id}/status`, { status }); }
  dossier(studentId: string, courseId: number) {
    return this.http.get<any>('/api/claims/dossier', { params: { studentId, courseId } });
  }

  // MS5 Duels et badges (via Gateway)
  leaderboard() { return this.http.get<any[]>('/api/leaderboard'); }
  badges(userId: string) { return this.http.get<any[]>(`/api/badges/${userId}`); }
  notifications(userId: string) { return this.http.get<any[]>(`/api/notifications/${userId}`); }
  profile(userId: string) { return this.http.get<any>(`/api/players/${userId}/profile`); }

  // Equipe : MS1 /api/courses, MS2 /api/quizzes, MS4 /api/forum/questions (toujours via la Gateway).
  // Chaque coequipier peut ajouter ici ses propres methodes (creer un quiz, repondre au forum...).
  list(url: string) { return this.http.get<any>(url); }
}
