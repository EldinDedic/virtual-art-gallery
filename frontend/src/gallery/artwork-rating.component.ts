import {DecimalPipe} from '@angular/common';
import {HttpClient, HttpErrorResponse} from '@angular/common/http';
import {Component, DestroyRef, inject, input, OnInit, output} from '@angular/core';
import {takeUntilDestroyed} from '@angular/core/rxjs-interop';

interface RatingSummary {
  average: number | null;
  count: number;
  ownStars: number | null;
}

@Component({
  selector: 'vag-artwork-rating',
  imports: [DecimalPipe],
  template: `
    <h3>Bewertung</h3>
    @if (summary; as rating) {
      <p>{{rating.count ? (rating.average | number:'1.1-1') + ' von 5 Sternen · ' : ''}}@if (rating.count === 0) {
        Noch keine Bewertungen
      } @else if (rating.count === 1) {
        1 Bewertung
      } @else {
        {{rating.count}} Bewertungen
      }</p>
      <div class="stars" role="group" aria-label="Sterne vergeben">
        @for (value of starValues; track value) {
          <button type="button" [attr.aria-label]="value === 1 ? '1 Stern' : value + ' Sterne'"
                  [attr.aria-pressed]="rating.ownStars === value" [attr.aria-disabled]="saving"
                  (click)="rate(value)">
            <span aria-hidden="true">{{value <= (rating.ownStars ?? 0) ? '★' : '☆'}}</span>
          </button>
        }
      </div>
      @if (saved) { <p role="status">Deine Bewertung wurde gespeichert.</p> }
    } @else if (!error) {
      <p role="status">Bewertung wird geladen …</p>
    }
    @if (error) {
      <p role="alert">{{error}}</p>
      @if (!summary) { <button type="button" (click)="load()">Erneut laden</button> }
    }
  `,
  styles: `
    :host { display: block; margin-block-start: 1.25rem; }
    h3, p { margin: 0 0 .35rem; }
    h3 { font-size: 1rem; }
    .stars { display: flex; flex-wrap: wrap; }
    .stars button {
      display: grid;
      place-items: center;
      inline-size: 44px;
      min-block-size: 44px;
      padding: 0;
      background: transparent;
      color: #76546b;
      font-size: 1.625rem;
    }
    .stars button:hover, .stars button:focus-visible { background: #f3edf1; }
    .stars button[aria-disabled="true"] { cursor: wait; }
  `
})
export class ArtworkRatingComponent implements OnInit {
  readonly artworkId = input.required<number>();
  readonly ratingAverageChange = output<number | null>();
  readonly starValues = [1, 2, 3, 4, 5];
  summary: RatingSummary | null = null;
  saving = false;
  saved = false;
  error = '';

  private readonly http = inject(HttpClient);
  private readonly destroyRef = inject(DestroyRef);

  private get endpoint(): string {
    return `/api/public/artworks/${this.artworkId()}/rating`;
  }

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.error = '';
    this.http.get<RatingSummary>(this.endpoint).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: summary => this.summary = summary,
      error: () => this.error = 'Die Bewertung konnte nicht geladen werden.'
    });
  }

  rate(stars: number): void {
    if (this.saving) return;
    this.saving = true;
    this.saved = false;
    this.error = '';
    this.http.put<RatingSummary>(this.endpoint, {stars}).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: summary => {
        this.summary = summary;
        this.saved = true;
        this.saving = false;
        this.ratingAverageChange.emit(summary.average);
      },
      error: (response: HttpErrorResponse) => {
        this.saving = false;
        this.error = response.status === 400
          ? 'Erlaube Cookies und öffne die Werkdetails erneut, um zu bewerten.'
          : 'Die Bewertung konnte nicht gespeichert werden. Versuche es erneut.';
      }
    });
  }
}
