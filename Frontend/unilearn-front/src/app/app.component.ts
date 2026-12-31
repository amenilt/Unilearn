import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { DatePipe, JsonPipe } from '@angular/common';
import { AuthService } from './auth.service';
import { ApiService } from './api.service';

type Tab = 'claims' | 'new' | 'manage' | 'duels' | 'cours' | 'quiz' | 'forum' | 'ia';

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
    <button [class.on]="tab() === 'ia'" (click)="open('ia')">IA (MS6)</button>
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
  <!-- ===== MS4 Forum Q&A (Akrem) : tout passe par la Gateway (/api/forum/...) ===== -->
  @if (tab() === 'forum') {
    <section class="card">
      <h2>Forum Q&amp;A <small>MS4 via la Gateway : /api/forum/questions</small></h2>
      @if (forumDown()) {
        <p class="muted">MS4 Forum n'est pas encore branche (la Gateway repond 503).</p>
      } @else {
        <form (ngSubmit)="askQuestion()">
          <div class="row">
            <label class="narrow">Cours (id)
              <input type="number" name="askCourse" min="1" [(ngModel)]="ask.courseId"></label>
            <label class="grow">Titre
              <input name="askTitle" maxlength="200" [(ngModel)]="ask.title" placeholder="Ex. Difference entre @Service et @Component ?"></label>
          </div>
          <label>Question
            <textarea name="askBody" rows="3" [(ngModel)]="ask.body"></textarea></label>
          <label>Tags (separes par des virgules)
            <input name="askTags" [(ngModel)]="ask.tags" placeholder="spring, java"></label>
          <button [disabled]="busy()">Poser la question</button>
        </form>
      }
      @for (q of questions(); track q.id) {
        <article class="claim">
          <div><b>{{ q.title }}</b> <span class="pill">cours {{ q.courseId }}</span>
            @if (q.solved) { <span class="pill st-RESOLVED">resolue</span> } @else { <span class="pill st-OPEN">ouverte</span> }
            @for (t of q.tags; track t) { <span class="pill">#{{ t }}</span> }</div>
          <div class="muted">{{ q.body }}</div>
          <div class="muted">par {{ q.authorId }} · {{ q.createdAt | date:'short' }} · {{ q.answers?.length || 0 }} reponse(s)
            <button class="ghost small" (click)="toggleQuestion(q.id)">{{ openQuestion() === q.id ? 'Masquer' : 'Voir les reponses' }}</button>
            @if (auth.hasRole('ADMIN')) { <button class="ghost small" (click)="deleteQuestion(q.id)">Supprimer (admin)</button> }
          </div>
          @if (openQuestion() === q.id) {
            @for (a of q.answers; track a.id) {
              <div class="answer" [class.accepted]="a.accepted">
                <b>{{ a.authorId }}</b> : {{ a.body }}
                <span class="pill">{{ a.votes }} vote(s)</span>
                @if (a.accepted) { <span class="pill st-RESOLVED">acceptee</span> }
                <button class="ghost small" (click)="vote(a.id)">+1</button>
                @if (!a.accepted) { <button class="ghost small" (click)="accept(a.id)">Accepter (enseignant)</button> }
              </div>
            } @empty { <p class="muted">Pas encore de reponse.</p> }
            <form class="inline" (ngSubmit)="reply(q.id)">
              <input name="reply" [(ngModel)]="replyText" placeholder="Votre reponse">
              <button [disabled]="busy()">Repondre</button>
            </form>
          }
        </article>
      } @empty { @if (!forumDown()) { <p class="muted">Aucune question pour le moment.</p> } }
    </section>
  }

  <!-- ===== MS2 Quiz (Ameni) : tout passe par la Gateway (/api/quizzes, /api/attempts, /api/disputes) ===== -->
  @if (tab() === 'quiz') {
    <section class="card">
      <h2>Quiz <small>MS2 via la Gateway : /api/quizzes</small></h2>
      @if (quizDown()) {
        <p class="muted">MS2 Quiz n'est pas encore branche (la Gateway repond 503).</p>
      } @else {
        @if (auth.hasRole('TEACHER') || auth.hasRole('ADMIN')) {
          <h3>Creer un quiz <small>MS2 verifie le cours dans MS1 (Feign) : publie -> 201, ferme -> 409</small></h3>
          <form (ngSubmit)="createQuiz()">
            <div class="row">
              <label class="narrow">Cours (id) <input type="number" name="qCourse" min="1" [(ngModel)]="newQuiz.courseId"></label>
              <label class="grow">Titre <input name="qTitle" [(ngModel)]="newQuiz.title" placeholder="Ex. Bases de Spring"></label>
              <label class="narrow">Duree (min) <input type="number" name="qDuration" min="1" [(ngModel)]="newQuiz.duration"></label>
            </div>
            @for (q of newQuiz.questions; track $index; let qi = $index) {
              <fieldset class="claim">
                <label>Question {{ qi + 1 }} <input [name]="'qText' + qi" [(ngModel)]="q.text"></label>
                <div class="row">
                  @for (o of q.options; track $index; let oi = $index) {
                    <label class="grow">Option {{ oi + 1 }} <input [name]="'qOpt' + qi + '-' + oi" [(ngModel)]="q.options[oi]"></label>
                  }
                  <label class="narrow">Bonne option
                    <select [name]="'qOk' + qi" [(ngModel)]="q.correct">
                      @for (o of q.options; track $index; let oi = $index) { <option [ngValue]="oi">{{ oi + 1 }}</option> }
                    </select></label>
                  <label class="narrow">Points <input type="number" min="1" [name]="'qPts' + qi" [(ngModel)]="q.points"></label>
                </div>
              </fieldset>
            }
            <button type="button" class="ghost small" (click)="addQuizQuestion()">+ Question</button>
            <button type="submit" [disabled]="busy()">Creer le quiz</button>
          </form>
        }

        <h3>Quiz disponibles</h3>
        @for (z of quizList(); track z.id) {
          <article class="claim">
            <div><b>#{{ z.id }} {{ z.title }}</b> <span class="pill">cours {{ z.courseId }}</span>
              <span class="pill">{{ z.questions?.length || 0 }} question(s)</span> <span class="pill">{{ z.duration }} min</span></div>
            <div class="actions">
              @if (auth.hasRole('STUDENT')) { <button class="small" (click)="startQuiz(z)">Passer le quiz</button> }
              @if (auth.hasRole('TEACHER') || auth.hasRole('ADMIN')) {
                <button class="small ghost" (click)="showQuizResults(z.id)">Resultats</button>
                <button class="small ghost" (click)="showQuizReport(z.id)">Rapport (MS1 + MS3 + MS4)</button>
              }
            </div>
            @if (playing()?.id === z.id) {
              <form (ngSubmit)="submitQuiz()">
                @for (q of z.questions; track q.id) {
                  <div class="answer"><b>{{ q.text }}</b> <span class="pill">{{ q.points }} pt(s)</span>
                    @for (o of q.options; track o.id) {
                      <label class="choice"><input type="radio" [name]="'ans' + q.id" [value]="o.id" [(ngModel)]="answers[q.id]"> {{ o.text }}</label>
                    }
                  </div>
                }
                <button type="submit" [disabled]="busy()">Envoyer mes reponses</button>
                <button type="button" class="ghost small" (click)="playing.set(null)">Annuler</button>
              </form>
            }
          </article>
        } @empty { <p class="muted">Aucun quiz pour le moment.</p> }

        @if (quizResultsOf()) {
          <h3>Resultats du quiz #{{ quizResultsOf() }}</h3>
          <ul>@for (r of quizResults(); track r.id) { <li>{{ r.studentId }} : {{ r.score }} pt(s) · {{ r.date | date:'short' }}</li> }
            @empty { <li class="muted">Aucune tentative.</li> }</ul>
        }
        @if (quizReport()) { <h3>Rapport</h3><pre>{{ quizReport() | json }}</pre> }

        @if (auth.hasRole('STUDENT')) {
          <h3>Mes resultats</h3>
          @for (r of myResults(); track r.attemptId) {
            <article class="claim">
              <div><b>{{ r.quizTitle }}</b> · {{ r.score }}/{{ r.maxScore }}
                <span class="pill" [class.st-RESOLVED]="r.passed" [class.st-REJECTED]="!r.passed">{{ r.passed ? 'reussi' : 'echoue' }}</span>
                <span class="muted">{{ r.date | date:'short' }}</span></div>
              @if (disputing() === r.attemptId) {
                <form class="inline" (ngSubmit)="disputeAttempt(r.attemptId)">
                  <input name="disputeReason" [(ngModel)]="disputeReason" placeholder="Motif (10 caracteres minimum)">
                  <button [disabled]="busy()">Envoyer</button>
                </form>
              } @else {
                <button class="small ghost" (click)="disputing.set(r.attemptId); disputeReason = ''">Contester la note</button>
              }
            </article>
          } @empty { <p class="muted">Aucune tentative.</p> }
          <h3>Mes contestations <small>creees dans MS3 ; la decision revient par RabbitMQ</small></h3>
          <ul>@for (d of myDisputes(); track d.id) {
              <li>Tentative {{ d.attemptId }} ({{ d.score }}/{{ d.maxScore }}) · reclamation #{{ d.claimId }}
                <span class="pill st-{{ d.status === 'ACCEPTED' ? 'RESOLVED' : d.status }}">{{ d.status }}</span></li>
            } @empty { <li class="muted">Aucune contestation.</li> }</ul>
        }
      }
    </section>
  }

  <!-- ===== MS6 AI (Med Aziz, Python FastAPI) via la Gateway : /api/ai/v1/... ===== -->
  @if (tab() === 'ia') {
    <section class="card">
      <h2>Assistant IA <small>MS6 (Python) via la Gateway : /api/ai/v1</small></h2>
      @if (!auth.hasRole('STUDENT')) {
        <p class="muted">MS6 est reserve aux etudiants (role STUDENT) : connecte-toi avec etu-001, etu-002 ou etu-003.</p>
      } @else {
        <h3>Mon profil d'apprentissage <small>stocke dans PostgreSQL (MS6)</small></h3>
        <form (ngSubmit)="saveAiProfile()">
          <label>Centres d'interet (separes par des virgules) <input name="aiInterests" [(ngModel)]="aiForm.interests"></label>
          <label>Objectifs <input name="aiGoals" [(ngModel)]="aiForm.goals"></label>
          <label>Preferences <input name="aiPrefs" [(ngModel)]="aiForm.preferences"></label>
          <button type="submit" [disabled]="busy()">Enregistrer mon profil</button>
        </form>

        <h3>Analyse de mes resultats <small>notes officielles de MS2 Quiz, analysees par MS6</small></h3>
        <div class="actions">
          <button class="small" (click)="analyzeMyQuizzes()" [disabled]="busy()">Analyser maintenant (synchrone)</button>
          <button class="small ghost" (click)="analyzeAsync()" [disabled]="busy()">Analyse asynchrone (RabbitMQ)</button>
          <button class="small ghost" (click)="loadAiRecommendations()" [disabled]="busy()">Cours recommandes</button>
        </div>
        @if (aiAnalysis()) {
          <article class="claim">
            <div><b>{{ aiAnalysis().assessment_count }} evaluation(s)</b> · moyenne <b>{{ aiAnalysis().average_score }} %</b>
              · derniere {{ aiAnalysis().latest_score }} %
              @if (aiAnalysis().score_change !== null) { · evolution {{ aiAnalysis().score_change > 0 ? '+' : '' }}{{ aiAnalysis().score_change }} pts }</div>
            @for (c of aiAnalysis().courses; track c.course_id) {
              <div class="muted">{{ c.course_title }} : {{ c.assessment_count }} quiz, moyenne {{ c.average_score }} %</div>
            }
          </article>
        }
        @if (aiRisk()) {
          <article class="claim">
            <div><b>Risque d'echec : {{ aiRisk().risk_level }}</b> ({{ aiRisk().risk_score }}/100)</div>
            @for (s of aiRisk().signals; track s.code) { <div class="muted">- {{ s.description }}</div> }
          </article>
        }
        @if (aiTask()) {
          <p class="muted">Tache asynchrone {{ aiTask().task_id }} : <b>{{ aiTask().status }}</b>
            @if (aiTask().result?.average_score !== undefined) { · moyenne {{ aiTask().result.average_score }} % }</p>
        }
        @if (aiRecoMessage()) { <p class="muted">{{ aiRecoMessage() }}</p> }
        @for (r of aiRecommendations(); track r.course_id) {
          <article class="claim"><div><b>{{ r.title }}</b> · pertinence {{ (r.score * 100).toFixed(0) }} %</div>
            <div class="muted">{{ r.matched_terms?.join(', ') }}</div></article>
        }
      }
    </section>
  }

  @if (tab() === 'cours') {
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
  // MS4 Forum
  questions = signal<any[]>([]);
  forumDown = signal(false);
  openQuestion = signal<string | null>(null);
  ask = { courseId: 1, title: '', body: '', tags: '' };
  replyText = '';
  // MS2 Quiz
  quizList = signal<any[]>([]);
  quizDown = signal(false);
  playing = signal<any>(null);
  answers: Record<number, number> = {};
  myResults = signal<any[]>([]);
  myDisputes = signal<any[]>([]);
  quizResultsOf = signal<number | null>(null);
  quizResults = signal<any[]>([]);
  quizReport = signal<any>(null);
  disputing = signal<number | null>(null);
  disputeReason = '';
  newQuiz = this.emptyQuiz();
  // MS6 AI
  aiForm = { interests: '', goals: '', preferences: '' };
  aiAnalysis = signal<any>(null);
  aiRisk = signal<any>(null);
  aiTask = signal<any>(null);
  aiRecommendations = signal<any[]>([]);
  aiRecoMessage = signal('');
  teamItems = signal<any[]>([]);
  teamDown = signal(false);
  teamTitle = signal('');
  teamUrl = signal('');
  private readonly teamPages: Record<string, { title: string; url: string }> = {
    cours: { title: 'Cours (MS1 - Ayoub)', url: '/api/courses' },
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
    if (tab === 'forum') this.loadForum();
    if (tab === 'quiz') this.loadQuiz();
    if (tab === 'ia') this.loadAi();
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

  // ===== MS4 Forum =====
  private loadForum() {
    this.forumDown.set(false);
    this.api.forumQuestions().subscribe({
      next: (q) => this.questions.set(q),
      error: (e) => (e?.status === 503 ? this.forumDown.set(true) : this.fail(e)),
    });
  }

  toggleQuestion(id: string) { this.openQuestion.set(this.openQuestion() === id ? null : id); this.replyText = ''; }

  askQuestion() {
    if (!this.ask.courseId || !this.ask.title.trim() || !this.ask.body.trim()) {
      this.error.set('Indique le cours, le titre et la question');
      return;
    }
    this.busy.set(true);
    const tags = this.ask.tags.split(',').map((t) => t.trim()).filter((t) => t);
    // l'auteur est relu dans le jeton par MS4 ; authorId sert seulement si la securite est desactivee
    this.api.askQuestion({ courseId: this.ask.courseId, authorId: this.auth.username(), title: this.ask.title, body: this.ask.body, tags })
      .subscribe({
        next: (q) => {
          this.busy.set(false);
          this.ask = { courseId: this.ask.courseId, title: '', body: '', tags: '' };
          this.loadForum();
          this.info.set(`Question publiee (MS4 a publie forum.question.created sur RabbitMQ)`);
        },
        error: (e) => { this.busy.set(false); this.fail(e); },
      });
  }

  reply(questionId: string) {
    if (!this.replyText.trim()) return;
    this.busy.set(true);
    this.api.answerQuestion(questionId, { authorId: this.auth.username(), body: this.replyText }).subscribe({
      next: () => { this.busy.set(false); this.replyText = ''; this.loadForum(); this.info.set('Reponse ajoutee'); },
      error: (e) => { this.busy.set(false); this.fail(e); },
    });
  }

  vote(answerId: string) {
    this.api.voteAnswer(answerId, this.auth.username()).subscribe({
      next: () => { this.loadForum(); this.info.set('Vote enregistre'); },
      error: (e) => (e?.status === 409 ? this.error.set('Tu as deja vote pour cette reponse (409)') : this.fail(e)),
    });
  }

  accept(answerId: string) {
    this.api.acceptAnswer(answerId).subscribe({
      next: () => { this.loadForum(); this.info.set('Reponse acceptee : la question est resolue'); },
      error: (e) => this.fail(e),
    });
  }

  deleteQuestion(id: string) {
    this.api.deleteQuestion(id).subscribe({
      next: () => { this.loadForum(); this.info.set('Question supprimee'); },
      error: (e) => this.fail(e),
    });
  }

  // ===== MS2 Quiz =====
  private emptyQuiz() {
    return { courseId: 1, title: '', duration: 10, questions: [this.emptyQuestion()] };
  }

  private emptyQuestion() { return { text: '', points: 1, options: ['', '', ''], correct: 0 }; }

  private loadQuiz() {
    const me = this.auth.username();
    this.quizDown.set(false);
    this.playing.set(null);
    this.quizResultsOf.set(null);
    this.quizReport.set(null);
    this.api.quizzes().subscribe({
      next: (q) => this.quizList.set(q),
      error: (e) => (e?.status === 503 ? this.quizDown.set(true) : this.fail(e)),
    });
    if (this.auth.hasRole('STUDENT')) {
      this.api.myQuizResults(me).subscribe({ next: (r) => this.myResults.set(r), error: (e) => this.fail(e) });
      this.api.myDisputes(me).subscribe({ next: (d) => this.myDisputes.set(d), error: (e) => this.fail(e) });
    }
  }

  addQuizQuestion() { this.newQuiz.questions.push(this.emptyQuestion()); }

  createQuiz() {
    const q = this.newQuiz;
    const questions = q.questions
      .filter((x) => x.text.trim())
      .map((x) => ({
        text: x.text.trim(),
        points: x.points || 1,
        options: x.options
          .map((text, i) => ({ text: text.trim(), correct: i === x.correct }))
          .filter((o) => o.text),
      }));
    if (!q.courseId || !q.title.trim() || !questions.length || questions.some((x) => x.options.length < 2)) {
      this.error.set('Indique le cours, le titre et au moins une question avec deux options');
      return;
    }
    this.busy.set(true);
    this.api.createQuiz({ courseId: q.courseId, title: q.title.trim(), duration: q.duration || 1, questions }).subscribe({
      next: (z) => {
        this.busy.set(false);
        this.newQuiz = this.emptyQuiz();
        this.loadQuiz();
        this.info.set(`Quiz #${z.id} cree (MS2 a verifie le cours ${z.courseId} dans MS1)`);
      },
      error: (e) => { this.busy.set(false); this.fail(e); },
    });
  }

  startQuiz(z: any) { this.answers = {}; this.playing.set(z); }

  submitQuiz() {
    const z = this.playing();
    const answers = (z?.questions ?? [])
      .filter((q: any) => this.answers[q.id] != null)
      .map((q: any) => ({ questionId: q.id, optionId: Number(this.answers[q.id]) }));
    if (!answers.length) { this.error.set('Choisis au moins une reponse'); return; }
    this.busy.set(true);
    this.api.submitQuiz(z.id, { studentId: this.auth.username(), answers }).subscribe({
      next: (a) => {
        this.busy.set(false);
        this.loadQuiz();
        this.info.set(`Quiz envoye : score ${a.score} (MS2 a publie quiz.completed sur RabbitMQ pour MS5)`);
      },
      error: (e) => { this.busy.set(false); this.fail(e); },
    });
  }

  showQuizResults(quizId: number) {
    this.quizReport.set(null);
    this.api.quizResults(quizId).subscribe({
      next: (r) => { this.quizResultsOf.set(quizId); this.quizResults.set(r); },
      error: (e) => this.fail(e),
    });
  }

  showQuizReport(quizId: number) {
    this.quizResultsOf.set(null);
    this.api.quizReport(quizId).subscribe({ next: (r) => this.quizReport.set(r), error: (e) => this.fail(e) });
  }

  disputeAttempt(attemptId: number) {
    if (this.disputeReason.trim().length < 10) { this.error.set('Le motif doit contenir au moins 10 caracteres'); return; }
    this.busy.set(true);
    this.api.disputeAttempt(attemptId, { studentId: this.auth.username(), reason: this.disputeReason.trim() }).subscribe({
      next: (d) => {
        this.busy.set(false);
        this.disputing.set(null);
        this.loadQuiz();
        this.info.set(`Contestation envoyee : reclamation #${d.claimId} creee dans MS3`);
      },
      error: (e) => { this.busy.set(false); this.fail(e); },
    });
  }

  // ---------------- MS6 AI ----------------
  private splitList(v: string) { return v.split(',').map((s) => s.trim()).filter((s) => s.length > 0); }

  loadAi() {
    this.aiAnalysis.set(null); this.aiRisk.set(null); this.aiTask.set(null);
    this.aiRecommendations.set([]); this.aiRecoMessage.set('');
    if (!this.auth.hasRole('STUDENT')) return;
    this.api.aiProfile().subscribe({
      next: (p) => (this.aiForm = { interests: (p.interests ?? []).join(', '), goals: (p.goals ?? []).join(', '),
        preferences: (p.preferences ?? []).join(', ') }),
      error: (e) => { if (e?.status === 404) this.info.set('Aucun profil IA : remplis-le puis enregistre.'); else this.fail(e); },
    });
  }

  saveAiProfile() {
    this.busy.set(true);
    const body = { interests: this.splitList(this.aiForm.interests), goals: this.splitList(this.aiForm.goals),
      preferences: this.splitList(this.aiForm.preferences) };
    this.api.saveAiProfile(body).subscribe({
      next: () => { this.busy.set(false); this.info.set('Profil IA enregistre dans MS6'); },
      error: (e) => { this.busy.set(false); this.fail(e); },
    });
  }

  /** Notes officielles de MS2 (via la Gateway) converties au format attendu par MS6. */
  private myQuizEntries(done: (entries: any[]) => void) {
    this.api.myQuizResults(this.auth.username()).subscribe({
      next: (rows) => {
        const entries = (rows ?? []).filter((r: any) => r.maxScore > 0).map((r: any) => ({
          course_id: r.courseId, course_title: r.quizTitle || ('Cours ' + r.courseId),
          assessment_id: 'quiz-' + r.quizId + '-' + r.attemptId,
          score_percent: Math.round((100 * r.score / r.maxScore) * 100) / 100, completed_at: r.date,
        }));
        if (!entries.length) { this.error.set("Passe d'abord au moins un quiz dans l'onglet Quiz (MS2)."); return; }
        done(entries);
      },
      error: (e) => this.fail(e),
    });
  }

  analyzeMyQuizzes() {
    this.myQuizEntries((results) => {
      this.api.aiAnalyze({ results }).subscribe({ next: (a) => this.aiAnalysis.set(a), error: (e) => this.fail(e) });
      if (results.length >= 2) {
        this.api.aiRisk({ results, completion_ratio: 1, missed_assessments: 0 })
          .subscribe({ next: (r) => this.aiRisk.set(r), error: (e) => this.fail(e) });
      }
    });
  }

  analyzeAsync() {
    this.myQuizEntries((results) => {
      this.api.aiTask({ results }).subscribe({
        next: (t) => { this.aiTask.set(t); this.pollAiTask(t.task_id, 0); },
        error: (e) => this.fail(e),
      });
    });
  }

  private pollAiTask(id: string, attempt: number) {
    setTimeout(() => this.api.aiTaskStatus(id).subscribe({
      next: (t) => { this.aiTask.set(t); if (t.status !== 'succeeded' && t.status !== 'failed' && attempt < 15) this.pollAiTask(id, attempt + 1); },
      error: (e) => this.fail(e),
    }), 1000);
  }

  loadAiRecommendations() {
    this.aiRecommendations.set([]); this.aiRecoMessage.set('');
    this.api.aiRecommendations().subscribe({
      next: (r) => { this.aiRecommendations.set(r.items ?? []); if (!(r.items ?? []).length) this.aiRecoMessage.set('Aucune recommandation pour ton profil.'); },
      error: (e) => {
        if (e?.status === 404) this.aiRecoMessage.set("Cree d'abord ton profil IA.");
        else if (e?.status === 502) this.aiRecoMessage.set('Recommandations indisponibles : MS6 attend les statistiques de quiz (/api/quizzes/insights/me) que MS2 ne fournit pas encore.');
        else this.fail(e);
      },
    });
  }

  private fail(e: any) {
    const status = e?.status;
    const msg = e?.error?.message ?? e?.message ?? 'Erreur';
    this.error.set(status === 401 ? 'Session expiree : reconnecte-toi (401)' : status === 403 ? 'Acces refuse pour ton role (403)' : `${status ?? ''} ${msg}`);
    if (status === 401) this.auth.logout();
  }
}
