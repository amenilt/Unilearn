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

  // MS4 Forum Q&A (Akrem) via la Gateway : /api/forum/... est reecrit en /api/... vers ms4-forum
  forumQuestions(courseId?: number) {
    return this.http.get<any[]>('/api/forum/questions', { params: courseId ? { course: courseId } : {} });
  }
  askQuestion(body: { courseId: number; authorId: string; title: string; body: string; tags: string[] }) {
    return this.http.post<any>('/api/forum/questions', body);
  }
  answerQuestion(questionId: string, body: { authorId: string; body: string }) {
    return this.http.post<any>(`/api/forum/questions/${questionId}/answers`, body);
  }
  voteAnswer(answerId: string, userId: string) { return this.http.post<any>(`/api/forum/answers/${answerId}/vote`, { userId }); }
  acceptAnswer(answerId: string) { return this.http.patch<any>(`/api/forum/answers/${answerId}/accept`, {}); }
  deleteQuestion(questionId: string) { return this.http.delete<void>(`/api/forum/questions/${questionId}`); }

  // MS2 Quiz (Ameni) via la Gateway : /api/quizzes, /api/attempts, /api/disputes -> lb://ms2-quiz
  quizzes() { return this.http.get<any[]>('/api/quizzes'); }
  createQuiz(body: any) { return this.http.post<any>('/api/quizzes', body); }
  submitQuiz(quizId: number, body: { studentId: string; answers: { questionId: number; optionId: number }[] }) {
    return this.http.post<any>(`/api/quizzes/${quizId}/submit`, body);
  }
  myQuizResults(studentId: string) { return this.http.get<any[]>('/api/quizzes/results', { params: { studentId } }); }
  quizResults(quizId: number) { return this.http.get<any[]>(`/api/quizzes/${quizId}/results`); }
  quizReport(quizId: number) { return this.http.get<any>(`/api/quizzes/${quizId}/report`); }
  disputeAttempt(attemptId: number, body: { studentId: string; reason: string }) {
    return this.http.post<any>(`/api/attempts/${attemptId}/disputes`, body);
  }
  myDisputes(studentId: string) { return this.http.get<any[]>('/api/disputes', { params: { studentId } }); }

  // MS6 AI (Med Aziz) via la Gateway : /api/ai/v1/... -> lb://ms6-ai (/api/v1/...)
  aiProfile() { return this.http.get<any>('/api/ai/v1/profile/me'); }
  saveAiProfile(body: any) { return this.http.put<any>('/api/ai/v1/profile/me', body); }
  aiAnalyze(body: any) { return this.http.post<any>('/api/ai/v1/analysis/results', body); }
  aiRisk(body: any) { return this.http.post<any>('/api/ai/v1/analysis/failure-risk', body); }
  aiTask(body: any) { return this.http.post<any>('/api/ai/v1/analysis/tasks/performance', body); }
  aiTaskStatus(taskId: string) { return this.http.get<any>(`/api/ai/v1/analysis/tasks/${taskId}`); }
  aiRecommendations() { return this.http.get<any>('/api/ai/v1/recommendations/courses'); }

  // Equipe : MS1 /api/courses, MS2 /api/quizzes, MS4 /api/forum/questions (toujours via la Gateway).
  // Chaque coequipier peut ajouter ici ses propres methodes (creer un quiz, repondre au forum...).
  list(url: string) { return this.http.get<any>(url); }
}
