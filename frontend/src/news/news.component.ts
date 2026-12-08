import {DatePipe} from '@angular/common';
import {HttpClient} from '@angular/common/http';
import {Component, effect, inject, input, signal} from '@angular/core';
import {FormControl, FormGroup, ReactiveFormsModule, Validators} from '@angular/forms';

interface NewsArticle {
  id: number;
  title: string;
  content: string;
  createdAt: string;
  published: boolean;
}

@Component({
  selector: 'vag-news',
  imports: [DatePipe, ReactiveFormsModule],
  template: `
    @if (error()) { <p role="alert">{{error()}}</p> }
    @if (staff()) {
      <button type="button" (click)="openEditor()">Meldung erstellen</button>
      @if (editorOpen()) {
        <form [formGroup]="form" (ngSubmit)="save()">
          <label>Titel<input formControlName="title" maxlength="150" required></label>
          <label>Text<textarea formControlName="content" maxlength="5000" required></textarea></label>
          <label class="publish-toggle"><input type="checkbox" formControlName="published">Veröffentlichen</label>
          <button type="submit" [disabled]="form.invalid || pending()">Speichern</button>
          <button type="button" (click)="editorOpen.set(false)">Abbrechen</button>
        </form>
      }
    }
    @if (!articles().length) { <p>{{pending() ? 'Meldungen werden geladen …' : 'Es sind keine Meldungen vorhanden.'}}</p> }
    @for (article of articles(); track article.id) {
      <article>
        <p><time [attr.datetime]="article.createdAt">{{article.createdAt | date:'dd.MM.yyyy'}}</time>
        @if (staff() && !article.published) { · Entwurf }</p>
        <h2>{{article.title}}</h2>
        <p class="article-content">{{article.content}}</p>
        @if (staff()) {
          <div class="actions">
            <button type="button" (click)="openEditor(article)">Bearbeiten</button>
            <button type="button" class="delete-button" [disabled]="pending()" (click)="remove(article)">Löschen</button>
          </div>
        }
      </article>
    }
  `,
  styles: `
    article { background: transparent; border-bottom: 1px solid #dedee2; padding: 1.25rem 0; }
    .article-content { white-space: pre-wrap; overflow-wrap: anywhere; }
    .publish-toggle { display: flex; gap: .5rem; align-items: center; margin: 0 0 1rem; }
    .publish-toggle input { width: auto; margin: 0; }
    form { margin: 1rem 0; }
    form button { margin-right: .5rem; }
  `
})
export class NewsComponent {
  readonly staff = input(false);
  readonly articles = signal<NewsArticle[]>([]);
  readonly error = signal('');
  readonly pending = signal(false);
  readonly editorOpen = signal(false);
  readonly form = new FormGroup({
    title: new FormControl('', {nonNullable:true, validators:[Validators.required, Validators.maxLength(150)]}),
    content: new FormControl('', {nonNullable:true, validators:[Validators.required, Validators.maxLength(5000)]}),
    published: new FormControl(false, {nonNullable:true})
  });

  private readonly http = inject(HttpClient);
  private editingId: number | null = null;

  constructor() {
    effect(onCleanup => {
      const path = this.staff() ? '/api/staff/news' : '/api/public/news';
      const request = this.load(path);
      onCleanup(() => request.unsubscribe());
    });
  }

  openEditor(article?: NewsArticle): void {
    this.editingId = article?.id ?? null;
    this.form.reset({title:article?.title ?? '', content:article?.content ?? '', published:article?.published ?? false});
    this.editorOpen.set(true);
  }

  save(): void {
    if (this.form.invalid || this.pending()) return;
    const data = this.form.getRawValue();
    if (!data.title.trim() || !data.content.trim()) {
      this.error.set('Titel und Meldungstext dürfen nicht leer sein.');
      return;
    }
    this.pending.set(true);
    this.error.set('');
    const request = this.editingId === null
      ? this.http.post<NewsArticle>('/api/staff/news', data)
      : this.http.put<NewsArticle>('/api/staff/news/' + this.editingId, data);
    request.subscribe({
      next: () => { this.editorOpen.set(false); this.load('/api/staff/news'); },
      error: () => this.fail('Die Meldung konnte nicht gespeichert werden.')
    });
  }

  remove(article: NewsArticle): void {
    if (!window.confirm('Diese Meldung löschen?')) return;
    this.pending.set(true);
    this.http.delete('/api/staff/news/' + article.id).subscribe({
      next: () => this.load('/api/staff/news'),
      error: () => this.fail('Die Meldung konnte nicht gelöscht werden.')
    });
  }

  private load(path: string) {
    this.pending.set(true);
    this.error.set('');
    this.articles.set([]);
    return this.http.get<NewsArticle[]>(path).subscribe({
      next: articles => { this.articles.set(articles); this.pending.set(false); },
      error: () => this.fail('Die Meldungen konnten nicht geladen werden.')
    });
  }

  private fail(message: string): void {
    this.error.set(message);
    this.pending.set(false);
  }
}
