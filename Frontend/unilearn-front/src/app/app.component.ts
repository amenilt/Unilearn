import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { DatePipe, JsonPipe } from '@angular/common';
import { AuthService } from './auth.service';
import { ApiService } from './api.service';

type Tab = 'claims' | 'new' | 'manage' | 'duels' | 'cours' | 'quiz' | 'forum';

@Component({
  selector: 'app-root',
  standalone: true,
  imports: [FormsModule, DatePipe, JsonPipe],
  template: `
<header>
  <div class="brand">UniLearn <span>Reclamations</span></div>
  @if (auth.token()) {
    <div class="who">{{ auth.username() }} · {{ auth.roles().join(', ') }}
      <button class="ghost" (click)="logout()">Deconnexion</button></div>
  }
</header>

@if (!auth.token()) {
  <section class="card login">
    <h2>Connexion (Keycloak)</h2>
    <form (ngSubmit)="login()">
      <label>Identifiant <input name="u" [(ngModel)]="username" autocomplete="username"></label>
      <label>Mot de passe <input name="p" type="password" [(ngModel)]="password" autocomplete="current-password"></label>
      <button type="submit" [disabled]="busy()">Se connecter</button>
    </form>
    @if (error()) { <p class="error">{{ error() }}</p> }
    <p class="hint">Comptes de demo : etu-001 / password (etudiant) · ens-010 / password (enseignant) · admin / admin</p>
  </section>
} @else {
  <nav>
    <button [class.on]="tab() === 'claims'" (click)="open('claims')">Mes reclamations</button>
    <button [class.on]="tab() === 'new'" (click)="open('new')">Nouvelle reclamation</button>
    @if (auth.hasRole('TEACHER') || auth.hasRole('ADMIN')) {
      <button [class.on]="tab() === 'manage'" (click)="open('manage')">Traiter (enseignant)</button>
    }
    <button [class.on]="tab() === 'duels'" (click)="open('duels')">Duels et badges</button>
    <!-- Onglets de l'equipe : chacun remplace le contenu de SON onglet (voir GUIDE-INTEGRATION.md) -->
    <button [class.on]="tab() === 'cours'" (click)="open('cours')">Cours (MS1)</button>
    <button [class.on]="tab() === 'quiz'" (click)="open('quiz')">Quiz (MS2)</button>
    <button [class.on]="tab() === 'forum'" (click)="open('forum')">Forum (MS4)</button>
  </nav>
  @if (error()) { <p class="error">{{ error() }}</p> }
  @if (info()) { <p class="ok">{{ info() }}</p> }

  @if (tab() === 'claims') {
    <section class="card">
      <h2>Mes reclamations <small>MS3 via la Gateway</small></h2>
      @for (c of claims(); track c.id) {
        <article class="claim">
          <div><b>#{{ c.id }} {{ c.subject }}</b> <span class="pill">{{ c.type }}</span>
            <span class="pill st-{{ c.status }}">{{ c.status }}</span> <span class="pill pr-{{ c.priority }}">{{ c.priority }}</span></div>
          <div class="muted">{{ c.description }}</div>
          <div class="muted">Cours {{ c.courseId }} · affectee a {{ c.assignedTo || '-' }} · {{ c.createdAt | date:'short' }}</div>
          @if (c.suggestion) { <div class="sugg">Suggestion du forum : {{ c.suggestion }}</div> }
        </article>
      } @empty { <p class="muted">Aucune reclamation.</p> }
    </section>
  }

  @if (tab() === 'new') {
    <section class="card">
      <h2>Nouvelle reclamation sur un cours <small>MS3 verifie l'etudiant et le cours (Feign)</small></h2>
      <form (ngSubmit)="create()">
        <label>Cours (MS1 via la Gateway)
          <select name="course" [(ngModel)]="form.courseId">
            @for (c of courses(); track c.id) {
              <option [ngValue]="c.id">{{ c.id }} - {{ c.title }} {{ c.available ? '' : '(ferme)' }}</option>
            }
          </select></label>
        <label>Sujet <input name="subject" [(ngModel)]="form.subject"></label>
        <label>Description <textarea name="desc" rows="3" [(ngModel)]="form.description"></textarea></label>
        <button type="submit" [disabled]="busy()">Deposer</button>
      </form>
    </section>
  }

  @if (tab() === 'manage') {
    <section class="card">
      <h2>Toutes les reclamations <small>changement de statut -> message RabbitMQ vers MS5</small></h2>
      @for (c of claims(); track c.id) {
        <article class="claim">
          <div><b>#{{ c.id }} {{ c.subject }}</b> · {{ c.studentId }}
            <span class="pill st-{{ c.status }}">{{ c.status }}</span> <span class="pill pr-{{ c.priority }}">{{ c.priority }}</span></div>
          <div class="actions">
            @for (s of nextStatuses(c.status); track s) {
              <button class="small" (click)="move(c.id, s)">-> {{ s }}</button>
            }
            @if (c.courseId) { <button class="small ghost" (click)="showDossier(c.studentId, c.courseId)">Dossier</button> }
          </div>
        </article>
      } @empty { <p class="muted">Aucune reclamation.</p> }
      @if (dossier()) { <h3>Dossier (MS1 + MS2 + MS4)</h3><pre>{{ dossier() | json }}</pre> }
    </section>
  }

  @if (tab() === 'duels') {
    <section class="card">
      <h2>Duels et badges <small>MS5 (Node.js) via la Gateway</small></h2>
      @if (profile()) {
        <p>Points : <b>{{ profile().points }}</b> · duels : {{ profile().duels }} · victoires : {{ profile().wins }}
          · fair-play (MS3) : <b>{{ profile().fairPlay?.fairPlayScore ?? '-' }}/100</b></p>
      }
      <h3>Mes badges</h3>
      <div>@for (b of badges(); track b.code) { <span class="pill">{{ b.name }}</span> } @empty { <span class="muted">Aucun badge</span> }</div>
      <h3>Classement</h3>
      <ol>@for (l of leaderboard(); track l.userId) { <li>{{ l.userId }} : {{ l.points }} pts</li> }</ol>
      <h3>Notifications (recues de MS3 par RabbitMQ)</h3>
      <ul>@for (n of notifications(); track n.id) { <li>{{ n.message }}</li> } @empty { <li class="muted">Aucune</li> }</ul>
    </section>
  }

  <!-- ===== Places reservees pour l'equipe : page simple, a enrichir par chaque proprietaire ===== -->
  @if (tab() === 'cours' || tab() === 'quiz' || tab() === 'forum') {
    <section class="card">
      <h2>{{ teamTitle() }} <small>via la Gateway : {{ teamUrl() }}</small></h2>
      @if (teamDown()) {
        <p class="muted">Service pas encore branche (la Gateway repond 503). Il apparaitra ici des qu'il sera inscrit dans Eureka.</p>
      }
      @for (it of teamItems(); track $index) {
        <article class="claim">
          <div><b>#{{ it.id }} {{ it.title ?? it.name ?? it.subject ?? '' }}</b></div>
          @if (it.description || it.content) { <div class="muted">{{ it.description ?? it.content }}</div> }
        </article>
      } @empty { @if (!teamDown()) { <p class="muted">Aucun element pour le moment.</p> } }
    </section>
  }
}
`,
})
export class AppComponent {
  auth = inject(AuthService);
  private api = inject(ApiService);

  username = '';
  password = '';
  form: { courseId: number | null; subject: string; description: string } = { courseId: 1, subject: '', description: '' };

  tab = signal<Tab>('claims');
  busy = signal(false);
  error = signal('');
  info = signal('');
  claims = signal<any[]>([]);
  courses = signal<any[]>([]);
  dossier = signal<any>(null);
  badges = signal<any[]>([]);
  leaderboard = signal<any[]>([]);
  notifications = signal<any[]>([]);
  profile = signal<any>(null);
  teamItems = signal<any[]>([]);
  teamDown = signal(false);
  teamTitle = signal('');
  teamUrl = signal('');
  private readonly teamPages: Record<string, { title: string; url: string }> = {
    cours: { title: 'Cours (MS1 - Ayoub)', url: '/api/courses' },
    quiz: { title: 'Quiz (MS2 - Ameni)', url: '/api/quizzes' },
    forum: { title: 'Forum (MS4 - Akrem)', url: '/api/forum/questions' },
  };

  constructor() {
    if (this.auth.token()) this.open('claims');
  }

  async login() {
    this.busy.set(true);
    this.error.set('');
    try {
      await this.auth.login(this.username, this.password);
      this.password = '';
      this.open('claims');
    } catch (e: any) {
      this.error.set(e.message);
    } finally {
      this.busy.set(false);
    }
  }

  logout() { this.auth.logout(); }

  open(tab: Tab) {
    this.tab.set(tab);
    this.error.set('');
    this.info.set('');
    this.dossier.set(null);
    const me = this.auth.username();
    if (tab === 'claims') this.api.claims(me).subscribe({ next: (c) => this.claims.set(c), error: (e) => this.fail(e) });
    if (tab === 'manage') this.api.claims().subscribe({ next: (c) => this.claims.set(c), error: (e) => this.fail(e) });
    if (tab === 'new') this.api.courses().subscribe({ next: (c) => this.courses.set(c), error: (e) => this.fail(e) });
    if (tab === 'duels') {
      this.api.profile(me).subscribe({ next: (p) => this.profile.set(p), error: (e) => this.fail(e) });
      this.api.badges(me).subscribe({ next: (b) => this.badges.set(b), error: (e) => this.fail(e) });
      this.api.leaderboard().subscribe({ next: (l) => this.leaderboard.set(l), error: (e) => this.fail(e) });
      this.api.notifications(me).subscribe({ next: (n) => this.notifications.set(n), error: (e) => this.fail(e) });
    }
    const page = this.teamPages[tab];
    if (page) {
      this.teamTitle.set(page.title);
      this.teamUrl.set(page.url);
      this.teamItems.set([]);
      this.teamDown.set(false);
      this.api.list(page.url).subscribe({
        next: (r) => this.teamItems.set(Array.isArray(r) ? r : (r?.content ?? [r])),
        error: (e) => (e?.status === 503 ? this.teamDown.set(true) : this.fail(e)),
      });
    }
  }

  create() {
    if (!this.form.courseId || !this.form.subject.trim() || !this.form.description.trim()) {
      this.error.set('Choisis un cours et remplis le sujet et la description');
      return;
    }
    this.busy.set(true);
    this.api.createClaim({ studentId: this.auth.username(), ...this.form }).subscribe({
      next: (c) => {
        this.busy.set(false);
        this.form = { courseId: 1, subject: '', description: '' };
        this.open('claims');
        this.info.set(`Reclamation #${c.id} deposee, affectee a ${c.assignedTo}`);
      },
      error: (e) => { this.busy.set(false); this.fail(e); },
    });
  }

  nextStatuses(status: string): string[] {
    return ({ OPEN: ['IN_PROGRESS', 'REJECTED'], IN_PROGRESS: ['RESOLVED', 'REJECTED'] } as Record<string, string[]>)[status] ?? [];
  }

  move(id: number, status: string) {
    this.api.changeStatus(id, status).subscribe({
      next: () => { this.open('manage'); this.info.set(`Reclamation #${id} -> ${status} (MS5 a ete prevenu par RabbitMQ)`); },
      error: (e) => this.fail(e),
    });
  }

  showDossier(studentId: string, courseId: number) {
    this.api.dossier(studentId, courseId).subscribe({ next: (d) => this.dossier.set(d), error: (e) => this.fail(e) });
  }

  private fail(e: any) {
    const status = e?.status;
    const msg = e?.error?.message ?? e?.message ?? 'Erreur';
    this.error.set(status === 401 ? 'Session expiree : reconnecte-toi (401)' : status === 403 ? 'Acces refuse pour ton role (403)' : `${status ?? ''} ${msg}`);
    if (status === 401) this.auth.logout();
  }
}
