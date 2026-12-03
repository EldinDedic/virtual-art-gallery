import {DecimalPipe} from '@angular/common';
import {HttpClient} from '@angular/common/http';
import {Component, computed, DestroyRef, inject, OnInit, signal} from '@angular/core';
import {takeUntilDestroyed} from '@angular/core/rxjs-interop';

interface ArtworkStatistics {
  artworkId: number;
  title: string;
  average: number | null;
  ratingCount: number;
  favorites: number;
  viewers: number;
}

@Component({
  selector: 'vag-artwork-statistics',
  imports: [DecimalPipe],
  template: `
    <section aria-labelledby="artwork-statistics-heading">
      <h2 id="artwork-statistics-heading">Kunstwerkstatistik</h2>
      @if (loading()) {
        <p role="status">Die Statistik wird geladen …</p>
      } @else if (failed()) {
        <p role="alert">Die Kunstwerkstatistik konnte nicht geladen werden.</p>
        <button type="button" (click)="load()">Erneut laden</button>
      } @else if (selected(); as artwork) {
        <label for="statistics-artwork">Kunstwerk</label>
        <select id="statistics-artwork" #artworkSelect [value]="artwork.artworkId"
                (change)="selectArtwork(artworkSelect.value)">
          @for (option of statistics(); track option.artworkId) {
            <option [value]="option.artworkId" [selected]="option.artworkId === artwork.artworkId">{{option.title}}</option>
          }
        </select>
        <dl class="metrics">
          <div>
            <dt>Durchschnittliche Sternbewertung</dt>
            <dd>{{ artwork.average === null ? '–' : (artwork.average | number:'1.1-1') + ' / 5' }}</dd>
          </div>
          <div><dt>Sternbewertungen</dt><dd>{{artwork.ratingCount | number}}</dd></div>
          <div><dt>Vergebene Herzen</dt><dd>{{artwork.favorites | number}}</dd></div>
          <div><dt>Einzelne angemeldete Betrachter</dt><dd>{{artwork.viewers | number}}</dd></div>
        </dl>
        @let percentage = favoritePercentage();
        <div class="favorite-rate">
          <h3 id="favorite-rate-label">Favoritenquote</h3>
          <strong>{{percentage === null ? '–' : (percentage | number:'1.0-1') + ' %'}}</strong>
        </div>
        @if (percentage !== null) {
          <progress aria-labelledby="favorite-rate-label" [value]="percentage" max="100"></progress>
        }
        <p>Jeder Customer zählt pro Werk einmal, sobald er die Details öffnet, Sterne vergibt oder das Werk als Favorit speichert.</p>
      } @else {
        <p>Es sind noch keine Kunstwerke vorhanden.</p>
      }
    </section>
  `,
  styles: `
    :host { display: block; margin-block: 1.5rem; }
    section { max-inline-size: 47rem; margin-inline: auto; padding: 1rem 1.25rem;
      border: 1px solid #d6c9d2; border-radius: .65rem; background: #fff; }
    h2 { margin-block: 0 1rem; }
    select { display: block; inline-size: 100%; margin-block: .4rem 1rem; }
    .metrics { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 1rem; }
    @media (max-width: 24rem) { .metrics { grid-template-columns: 1fr; } }
    .metrics > div { display: flex; flex-direction: column-reverse; gap: .25rem; }
    dd { margin: 0; font-size: 1.45rem; font-weight: 700; }
    .favorite-rate { display: flex; align-items: baseline; justify-content: space-between;
      gap: .5rem; border-top: 1px solid #d6c9d2; padding-top: .75rem; }
    h3 { margin: 0; font-size: 1rem; }
    progress { inline-size: 100%; accent-color: #76546b; }
    p { margin-block-end: 0; }
  `
})
export class ArtworkStatisticsComponent implements OnInit {
  private readonly http = inject(HttpClient);
  private readonly destroyRef = inject(DestroyRef);
  private readonly selectedId = signal<number | null>(null);
  protected readonly statistics = signal<ArtworkStatistics[]>([]);
  protected readonly loading = signal(true);
  protected readonly failed = signal(false);
  protected readonly selected = computed(() =>
    this.statistics().find(artwork => artwork.artworkId === this.selectedId()) ?? this.statistics()[0]);
  protected readonly favoritePercentage = computed(() => {
    const artwork = this.selected();
    return artwork?.viewers ? 100 * artwork.favorites / artwork.viewers : null;
  });

  ngOnInit(): void {
    this.load();
  }

  protected selectArtwork(id: string): void {
    this.selectedId.set(Number(id));
  }

  protected load(): void {
    this.loading.set(true);
    this.failed.set(false);
    this.http.get<ArtworkStatistics[]>('/api/admin/artwork-statistics')
      .pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
        next: statistics => {
          this.statistics.set(statistics);
          this.loading.set(false);
        },
        error: () => {
          this.failed.set(true);
          this.loading.set(false);
        }
      });
  }
}
