import {DatePipe} from '@angular/common';
import {Component, computed, input, output} from '@angular/core';

export interface AccountProfile {
  username?: string | null;
  email?: string | null;
  registrationNumber?: string | null;
  firstname?: string | null;
  lastname?: string | null;
  birthdate?: string | null;
  phoneNumber?: string | null;
  street?: string | null;
  houseNumber?: string | null;
  zipCode?: number | null;
  city?: string | null;
  country?: string | null;
}

@Component({
  selector: 'vag-customer-profile-overview',
  imports: [DatePipe],
  template: `
    @let data = profile();
    <article class="profile-card" aria-label="Profilübersicht">
      <div class="profile-identity">
        <div class="profile-icon">
          <img src="/assets/navigation/vag-account-icon.svg" alt="" width="28" height="28">
        </div>
        <div class="profile-account">
          <strong>{{data.username || '—'}}</strong>
          <p>{{role()}}</p>
          <p>Registrierungsnummer: <span>{{data.registrationNumber || '—'}}</span></p>
        </div>
      </div>

      <section aria-labelledby="personal-profile-heading">
        <h2 id="personal-profile-heading">Persönliche Daten</h2>
        <dl>
          @if (role() !== 'Admin') {
            <div><dt>Vorname</dt><dd>{{data.firstname || '—'}}</dd></div>
            <div><dt>Nachname</dt><dd>{{data.lastname || '—'}}</dd></div>
          }
          @if (role() === 'Customer') {
            <div>
              <dt>Geburtsdatum</dt>
              <dd>{{data.birthdate ? ((data.birthdate + 'T00:00:00Z') | date:'dd.MM.yyyy':'UTC') : '—'}}</dd>
            </div>
          }
          <div><dt>E-Mail-Adresse</dt><dd>{{data.email || '—'}}</dd></div>
          @if (role() !== 'Admin') {
            <div><dt>Telefonnummer</dt><dd>{{data.phoneNumber || '—'}}</dd></div>
          }
        </dl>
      </section>

      @if (role() === 'Customer') {
      <section aria-labelledby="address-profile-heading">
        <h2 id="address-profile-heading">Adresse</h2>
        <dl>
          <div><dt>Straße und Hausnummer</dt><dd>{{streetAddress() || '—'}}</dd></div>
          <div><dt>Postleitzahl</dt><dd>{{data.zipCode ?? '—'}}</dd></div>
          <div><dt>Ort</dt><dd>{{data.city || '—'}}</dd></div>
          <div><dt>Land</dt><dd>{{data.country || '—'}}</dd></div>
        </dl>
      </section>
      }

      <div class="profile-actions">
        <button type="button" [disabled]="saving()" (click)="passwordRequested.emit()">Passwort ändern</button>
        <button class="profile-edit-action" type="button" [disabled]="saving()" (click)="editRequested.emit()">Daten ändern</button>
      </div>
    </article>
  `,
  styles: `
    :host { display: block; max-inline-size: 37rem; margin-inline: auto; }
    .profile-card { border: 1px solid #dedee2; border-radius: .75rem; padding: clamp(1rem, 3vw, 1.5rem); }
    .profile-identity { display: flex; align-items: center; gap: .875rem; }
    .profile-icon { display: grid; place-items: center; flex: none; inline-size: 3rem; block-size: 3rem;
      border-radius: 50%; background: #f0edf5; }
    .profile-icon img { display: block; inline-size: 28px; block-size: 28px; object-fit: contain; }
    .profile-account { min-inline-size: 0; overflow-wrap: anywhere; }
    .profile-account strong { font-size: 1.125rem; }
    .profile-account p { margin: .25rem 0 0; color: #625e67; }
    .profile-account span { color: #29262b; }
    section { border-block-start: 1px solid #dedee2; margin-block-start: 1.25rem; padding-block-start: 1.25rem; }
    h2 { font-size: 1.125rem; margin: 0 0 1rem; }
    dl { display: grid; gap: .875rem; margin: 0; }
    dl > div { display: grid; grid-template-columns: minmax(0, 2fr) minmax(0, 3fr);
      column-gap: 1rem; align-items: baseline; }
    dt { color: #625e67; overflow-wrap: anywhere; }
    dd { margin: 0; min-inline-size: 0; font-weight: 600; overflow-wrap: anywhere; }
    .profile-actions { display: flex; flex-wrap: wrap; justify-content: space-between; gap: .75rem;
      border-block-start: 1px solid #dedee2; margin-block-start: 1.25rem; padding-block-start: 1.25rem; }
    @media (max-width: 480px) {
      dl > div { grid-template-columns: minmax(0, 1fr); gap: .25rem; }
      .profile-actions > button { flex: 1 1 9rem; }
    }
  `
})
export class CustomerProfileOverviewComponent {
  readonly profile = input.required<AccountProfile>();
  readonly role = input.required<'Customer' | 'Employee' | 'Admin'>();
  readonly saving = input(false);
  readonly editRequested = output<void>();
  readonly passwordRequested = output<void>();

  protected readonly streetAddress = computed(() => {
    const data = this.profile();
    return [data.street, data.houseNumber].filter(Boolean).join(' ');
  });
}
