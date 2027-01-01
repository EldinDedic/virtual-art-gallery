import {Component, forwardRef, input} from '@angular/core';
import {ControlValueAccessor, NG_VALUE_ACCESSOR} from '@angular/forms';
import {ArtworkSize, formatArtworkSize, parseArtworkSize} from './artwork-size';

@Component({
  selector: 'vag-artwork-size-input',
  providers: [{
    provide: NG_VALUE_ACCESSOR,
    useExisting: forwardRef(() => ArtworkSizeInputComponent),
    multi: true
  }],
  template: `
    <fieldset [disabled]="disabled">
      <legend>{{caption()}}</legend>
      <div class="dimensions">
        <label>Höhe
          <input type="text" inputmode="decimal" required [value]="size.height"
                 (input)="update('height', $event)" (blur)="onTouched()"
                 [attr.aria-invalid]="invalid('height')" aria-describedby="size-unit">
        </label>
        <span aria-hidden="true">×</span>
        <label>Breite
          <input type="text" inputmode="decimal" required [value]="size.width"
                 (input)="update('width', $event)" (blur)="onTouched()"
                 [attr.aria-invalid]="invalid('width')" aria-describedby="size-unit">
        </label>
        <span id="size-unit">cm</span>
      </div>
      @if (invalid('height') || invalid('width')) {
        <p role="alert">Bitte positive Zahlen eingeben, zum Beispiel 35,56 × 25,4 cm.</p>
      }
    </fieldset>
  `,
  styles: `
    fieldset { border: 0; margin: 0 0 var(--size-field-gap, 24px); padding: 0; min-inline-size: 0; }
    legend { padding: 0; }
    .dimensions {
      display: grid;
      grid-template-columns: minmax(0, 1fr) auto minmax(0, 1fr) auto;
      align-items: end;
      gap: .6rem;
      margin-top: .5rem;
    }
    label { min-width: 0; }
    input { margin: .35rem 0 0; padding-block: var(--size-padding, 12px); }
    span { padding-block: var(--size-padding, 12px); }
    input[aria-invalid="true"] { border-color: #c62828; }
    p { margin: .5rem 0 0; color: #a02222; }
  `
})
export class ArtworkSizeInputComponent implements ControlValueAccessor {
  readonly caption = input('Maße');
  size: ArtworkSize = {height: '', width: ''};
  disabled = false;
  onTouched = () => {};
  private onChange: (value: string | null) => void = () => {};

  writeValue(value: string | null): void {
    this.size = parseArtworkSize(value) ?? {height: '', width: ''};
  }

  registerOnChange(fn: (value: string | null) => void): void {
    this.onChange = fn;
  }

  registerOnTouched(fn: () => void): void {
    this.onTouched = fn;
  }

  setDisabledState(disabled: boolean): void {
    this.disabled = disabled;
  }

  update(key: keyof ArtworkSize, event: Event): void {
    const input = event.target as HTMLInputElement;
    const value = input.value.replace('.', ',');
    if (!/^\d*(?:,\d*)?$/.test(value) || value.length > 125) {
      input.value = this.size[key];
      return;
    }
    input.value = value;
    this.size[key] = value;
    this.onChange(formatArtworkSize(this.size));
  }

  invalid(key: keyof ArtworkSize): boolean {
    const value = this.size[key];
    return !!value && (!/^\d+(?:,\d+)?$/.test(value) || !/[1-9]/.test(value));
  }
}
