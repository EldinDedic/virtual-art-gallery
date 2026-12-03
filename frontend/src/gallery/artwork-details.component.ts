import {HttpClient} from '@angular/common/http';
import {Component, computed, DestroyRef, inject, input, OnInit, signal} from '@angular/core';
import {takeUntilDestroyed} from '@angular/core/rxjs-interop';
import {ArtworkEditorField, artworkDetailFields, artworkPriceFormat} from './artwork-editor-fields';

export interface ArtworkDetailSummary {
  artworkId: number;
  title?: string;
  artistName?: string;
  description?: string;
  size?: string;
  creationDate?: string;
  price?: number;
  rentPrice?: number;
  responseTechniqueDto?: {
    name?: string;
    responseMaterialDtos?: {name?: string}[];
  };
}

type DetailValue = string | number | boolean | null | undefined;
const emptyValues = new Set(['', '-', '–', '—']);
const placeholderDescriptions = new Set(['descr', 'Kunstwerk aus der Virtual Art Gallery Beispielsammlung.']);

@Component({
  selector: 'vag-artwork-details',
  template: `
    @if (title(); as title) {
      <h2>{{title}}</h2>
    }
    <ng-content />
    <dl class="artwork-facts" aria-label="Werkdetails">
      @for (row of rows(); track row.key) {
        <div>
          <dt>{{row.label}}</dt>
          <dd>{{row.value}}</dd>
        </div>
      }
    </dl>
    @if (failed()) {
      <p role="alert">Die zusätzlichen Werkdetails konnten nicht geladen werden.</p>
    } @else if (details() === null) {
      <p role="status">Werkdetails werden geladen …</p>
    }
  `,
  styles: `
    .artwork-facts { display: grid; gap: .875rem; margin: 0 0 1rem; line-height: 1.45; }
    dt { font-weight: 700; }
    dd { margin: 0; overflow-wrap: anywhere; white-space: pre-line; }
    h2 { margin: 0 0 .875rem; overflow-wrap: anywhere; font: 600 clamp(1.25rem, 3vw, 1.85rem)/1.15 Georgia, serif; }
  `
})
export class ArtworkDetailsComponent implements OnInit {
  readonly artwork = input.required<ArtworkDetailSummary>();
  readonly showEmpty = input(false);
  readonly details = signal<Readonly<Record<string, DetailValue>> | null>(null);
  readonly failed = signal(false);
  private readonly http = inject(HttpClient);
  private readonly destroyRef = inject(DestroyRef);

  readonly title = computed(() => {
    const title = this.artwork().title?.trim() ?? '';
    return emptyValues.has(title) ? null : title;
  });

  readonly rows = computed(() => {
    const artwork = this.artwork();
    const details = this.details();
    const technique = artwork.responseTechniqueDto;
    const material = technique?.responseMaterialDtos
      ?.map(entry => entry.name?.trim() ?? '').filter(name => !emptyValues.has(name)).join(', ');
    const basicValues: Readonly<Record<string, DetailValue>> = {
      artistId: artwork.artistName,
      size: artwork.size?.trim() === 'height x width' ? null : artwork.size,
      creationDate: artwork.creationDate?.trim().replace(/^(\d{4})-\d{2}-\d{2}$/, '$1'),
      price: artwork.price,
      rentPrice: artwork.rentPrice,
      description: placeholderDescriptions.has(artwork.description?.trim() ?? '') ? null : artwork.description,
      techniqueName: technique?.name,
      materialNames: material
    };

    return artworkDetailFields.flatMap(field => {
      const additional = field.key.startsWith('details.');
      const value = this.displayValue(field, additional ? details?.[field.key.slice('details.'.length)] : basicValues[field.key]);
      return value || (this.showEmpty() && (!additional || details !== null))
        ? [{key: field.key, label: field.label, value: value ?? '–'}]
        : [];
    });
  });

  ngOnInit(): void {
    this.http.get<Readonly<Record<string, DetailValue>>>(`/api/public/artworks/${this.artwork().artworkId}/details`)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({next: details => this.details.set(details), error: () => this.failed.set(true)});
  }

  private displayValue(field: ArtworkEditorField, value: DetailValue): string | null {
    if (field.options) return field.options.find(option => option.value === value)?.label ?? null;
    if (typeof value === 'number' && field.type === 'currency') {
      return Number.isFinite(value) ? artworkPriceFormat.format(value) : null;
    }
    const text = typeof value === 'string' ? value.trim() : '';
    return emptyValues.has(text) ? null : text;
  }
}
