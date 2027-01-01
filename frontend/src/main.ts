import {afterNextRender, Component, DestroyRef, inject, Injector, LOCALE_ID, provideZoneChangeDetection} from '@angular/core';
import {bootstrapApplication} from '@angular/platform-browser';
import {HttpClient, provideHttpClient, withInterceptors, HttpInterceptorFn} from '@angular/common/http';
import {CommonModule, Location, registerLocaleData} from '@angular/common';
import localeDeAt from '@angular/common/locales/de-AT';
import {takeUntilDestroyed} from '@angular/core/rxjs-interop';
import {ActivatedRoute, provideRouter, Router, RouterLink, RouterOutlet, withHashLocation} from '@angular/router';
import {FormsModule} from '@angular/forms';
import {catchError, EMPTY, exhaustMap, filter, finalize, fromEvent, interval, merge, Observable, tap} from 'rxjs';
import {CheckoutComponent} from './orders/checkout.component';
import {DepositNoticesComponent} from './orders/deposit-notices.component';
import {OrderHistoryComponent} from './orders/order-history.component';
import {EmployeeDashboardComponent} from './orders/employee-dashboard.component';
import {NewsComponent} from './news/news.component';
import {mainNavigationPages, MainNavigationComponent, type NavigationRole} from './navigation/main-navigation.component';
import {RevealNavigationDirective} from './navigation/reveal-navigation.directive';
import {AdminCustomerFormComponent, type AdminCustomerCreation} from './accounts/admin-customer-form.component';
import {CustomerRegistrationFormComponent, type CustomerRegistration} from './accounts/customer-registration-form.component';
import {CustomerProfileOverviewComponent, type AccountProfile} from './accounts/customer-profile-overview.component';
import {ArtworkRatingComponent} from './gallery/artwork-rating.component';
import {ArtworkRatingsService} from './gallery/artwork-ratings.service';
import {ArtworkFavoriteComponent} from './gallery/artwork-favorite.component';
import {ArtworkFavoritesService} from './gallery/artwork-favorites.service';
import {CustomerArtworkInteractions} from './gallery/customer-artwork-interactions.service';
import {ArtworkStatisticsComponent, type ArtworkStatistics} from './gallery/artwork-statistics.component';
import {ArtworkImageViewerComponent} from './gallery/artwork-image-viewer.component';
import {ArtworkDetailsComponent} from './gallery/artwork-details.component';
import {galleryImageSource, type GalleryImage, useGalleryImageFallback} from './gallery/gallery-image-source';
import {ArtworkImageChanges, ArtworkImageEditorComponent} from './gallery/artwork-image-editor.component';
import {ArtworkSizeInputComponent} from './gallery/artwork-size-input.component';
import {formatArtworkSize, parseArtworkSize} from './gallery/artwork-size';
import {adminArtworkFields, artworkPriceFormat, EditorOption, parseArtworkPrice, staffArtworkFields} from './gallery/artwork-editor-fields';
import {ArtworkBookings, ArtworkOffer, CART_LIMIT, CartItem, CartRentalPeriod, CartSelection, GUEST_SELECTION_KEY,
  artworkIsBookable, createCartItem, readGuestSelection, saveGuestSelection} from './orders/cart';
import {CheckoutResult, OrderType, OrderView, RentalQuote, RentalUpdate, StaffAction, TestOutcome} from './orders/order.model';
const auth: HttpInterceptorFn = (request, next) => {
  const sessionToken = sessionStorage.getItem('vag-token');
  const url = new URL(request.url, window.location.origin);
  if (!sessionToken || url.origin !== window.location.origin || !url.pathname.startsWith('/api/') || url.pathname.startsWith('/api/public/')) {
    return next(request);
  }
  return next(request.clone({setHeaders:{Authorization:'Bearer ' + sessionToken}})).pipe(
    tap({error: response => {
      if (response.status === 401 && sessionStorage.getItem('vag-token') === sessionToken) {
        window.dispatchEvent(new Event('vag:session-expired'));
      }
    }})
  );
};
interface DemoAccount {
  role: string;
  username: string;
}

interface Field {
  key: string;
  label: string;
  type?: string;
  required?: boolean;
  profile?: boolean;
  maxLength?: number;
  options?: EditorOption[];
  stacked?: boolean;
  commaSeparated?: boolean;
}
const artistFields: Field[] = [
  {key:'firstname', label:'Vorname', maxLength:255},
  {key:'lastname', label:'Nachname', required:true, maxLength:255},
  {key:'phoneNumber', label:'Telefon', type:'tel', maxLength:255},
  {key:'email', label:'E-Mail', type:'email', profile:true, maxLength:254},
  {key:'birthdate', label:'Geburtsdatum', type:'date'},
  {key:'birthPlace', label:'Geburtsort', profile:true, maxLength:255},
  {key:'deathDate', label:'Sterbedatum', type:'date', profile:true},
  {key:'deathPlace', label:'Sterbeort', profile:true, maxLength:255},
  {key:'mainResidence', label:'Hauptwohnsitz', profile:true, maxLength:255},
  {key:'nationality', label:'Nationalität', profile:true, maxLength:255},
  {key:'occupation', label:'Beruf', profile:true, maxLength:255},
  {key:'artMovement', label:'Kunstrichtung', profile:true, maxLength:255, stacked:true, commaSeparated:true},
  {key:'artStyle', label:'Kunststil', type:'textarea', profile:true, maxLength:2000, stacked:true, commaSeparated:true},
  {key:'preferredSubjects', label:'Bevorzugte Motive', type:'textarea', profile:true, maxLength:2000, stacked:true, commaSeparated:true},
  {key:'paintingTechniques', label:'Maltechnik', type:'textarea', profile:true, maxLength:2000, stacked:true, commaSeparated:true},
  {key:'activePeriod', label:'Schaffensperiode', profile:true, maxLength:255, stacked:true},
  {key:'bio', label:'Biografie', type:'textarea', maxLength:255, stacked:true}
];
interface GalleryArtist {
  artistId: number;
  fullName: string;
  imageEntity?: GalleryImage | null;
}
interface ArtistOverviewPosition {
  artistId: number;
  viewportTop?: number;
}
interface ArtworkOverviewPosition {
  artworkId: number;
  viewportTop?: number;
  scrollTop: number;
}
interface AccountRow {
  id: number;
  username: string;
  roles: string[];
  unlocked: boolean;
  activationPending: boolean;
}

@Component({selector:'vag-gallery',standalone:true,imports:[CommonModule,FormsModule,RouterLink,MainNavigationComponent,RevealNavigationDirective,AdminCustomerFormComponent,CustomerRegistrationFormComponent,CustomerProfileOverviewComponent,CheckoutComponent,DepositNoticesComponent,OrderHistoryComponent,EmployeeDashboardComponent,NewsComponent,ArtworkRatingComponent,ArtworkFavoriteComponent,ArtworkImageViewerComponent,ArtworkImageEditorComponent,ArtworkSizeInputComponent,ArtworkDetailsComponent,ArtworkStatisticsComponent],
host: {'(window:keydown.escape)': 'closeDetailsOnEscape($event)'},
template:`
 @if (restoringSession) {
   <p role="status">Anmeldung wird geprüft …</p>
 } @else {
 <ng-template #statisticsStatus>
   @if (artworkStatisticsState === 'loading') {
     <p role="status">Die Kunstwerkstatistik wird geladen …</p>
   } @else if (artworkStatisticsState === 'error') {
     <p role="alert">Die Kunstwerkstatistik konnte nicht geladen werden.</p>
     <button type="button" (click)="loadArtworkStatistics()">Erneut laden</button>
   }
 </ng-template>
<div [class.home-wall]="page === 'home'" [class.gallery-wall]="page === 'artworks'" [class.artist-wall]="page === 'artists'"
     [class.news-wall]="page === 'news' || page === 'staff-news'" [attr.inert]="selected ? '' : null">
<header [revealNavigation]="navigationPages.has(page)">
  <vag-main-navigation [role]="navigationRole" [page]="page" [cartCount]="gallerySelectionCount" [username]="user?.username ?? null"
                       (refreshGallery)="load('artworks')" (signOut)="logout($event)" />
</header>
<main>
@if (page !== 'home') {
<h1>{{page==='dashboard'?'Dashboard':page==='favorites'?'Favoriten':page==='artists'?'Unsere Künstler':page==='login'?'Willkommen zurück':page==='register'?'Registrieren':page==='profile'?(accountId === null ? (profileEditing ? 'Profildaten ändern' : 'Mein Profil') : 'Konto bearbeiten'):page==='password'?'Passwort ändern':page==='accounts'?'Kontoverwaltung':page==='account-create'?'Konto anlegen':page==='newsletters'?'Newsletter':page==='newsletter'?'Newsletter erstellen':page==='contact'?'Galerie kontaktieren':page==='news'?'Kunstnews':page==='staff-news'?'Kunstnews verwalten':page==='checkout'&&!checkoutResult?.order?'Warenkorb und Checkout':(page==='orders'||page==='checkout')?'Meine Bestellungen':page==='staff-orders'?(navigationRole==='employee'?'Abholungen & Rückgaben':'Bestellungen verwalten'):page==='password-help'?'Passworthilfe':page==='registration-confirmation'?'Bestätigungslink anfordern':page==='reset'?(employeeInvitation?'Mitarbeiterkonto aktivieren':'Passwort festlegen'):page==='activate'?'Konto bestätigen':page==='terms'?'Nutzungsbedingungen der Demo':page==='faq'?'Häufige Fragen':page==='imprint'?'Impressum':page==='privacy'?'Datenschutz':page==='reset'?'Passwort zurücksetzen':page==='edit'?'Eintrag bearbeiten':availability==='BUYING'?'Kunst kaufen':availability==='RENTING'?'Kunst leihen':'Kunst entdecken'}}</h1>
<p class="registration-number" *ngIf="page==='profile' && user && !ownProfileOverview">Registrierungsnummer: {{draft.registrationNumber}}</p><p role="alert">{{error}}</p><p role="status">{{message}}</p>
}
@if (page === 'home') {
  <div class="home-entry-panel">
    <h1>Virtual Art Gallery</h1>
    <div class="entry-actions">
      <a routerLink="/artworks">Zur Galerie</a>
      <a routerLink="/artists">Künstler entdecken</a>
      @if (!user) {
        <a routerLink="/login">Anmelden/Registrieren</a>
      }
    </div>
    <p role="alert">{{error}}</p><p role="status">{{message}}</p>
  </div>
  <img class="home-gallery-image" src="/assets/vag/home-gallery-globe-1600.webp"
       srcset="/assets/vag/home-gallery-globe-960.webp 960w, /assets/vag/home-gallery-globe-1600.webp 1600w, /assets/vag/home-gallery-globe-2400.webp 2400w"
       sizes="(max-width: 600px) 960px, 100vw"
       width="1600" height="900" fetchpriority="high" decoding="async"
       alt="">
} @else if (page === 'dashboard') {
  @if (staff) {
    @if (navigationRole === 'employee') { <vag-employee-dashboard /> }
    <div class="entry-actions">
      <a routerLink="/artworks">Kunstwerke verwalten</a>
      <a routerLink="/staff-orders">{{navigationRole === 'employee' ? 'Abholungen & Rückgaben' : 'Bestellungen öffnen'}}</a>
    </div>
  }
} @else if (page === 'login') {
  <form id="vag-sign-in" #loginForm="ngForm" (ngSubmit)="login()">
    <label>Benutzername<input name="username" [(ngModel)]="username" required autocomplete="username"></label>
    <label>Passwort<input name="password" [(ngModel)]="password" required type="password" autocomplete="current-password"></label>
    <div class="login-actions">
      <button type="submit" [disabled]="loginForm.invalid || busy">Anmelden</button>
      @if (!user && registrationAllowed) {
        <button type="button" [disabled]="busy" (click)="openRegister()">Registrieren</button>
      }
      <button type="button" (click)="openPasswordHelp()">Passwort vergessen?</button>
      <button type="button" (click)="openPasswordHelp('registration-confirmation')">Bestätigungslink anfordern</button>
    </div>
  </form>
}
@else if (page === 'register') {
  @if (registrationAllowed) {
    <vag-customer-registration-form [saving]="busy" (registered)="registerCustomer($event)"
                                    (cancelled)="load(kind)" (signIn)="page = 'login'" />
  }
}
@else if(page==='activate'){<p>Bestätige dein Konto, um dich mit deinem Benutzernamen anzumelden.</p><button (click)="confirmAccount()" [disabled]="busy || !activationToken">Konto bestätigen</button>}
@else if(page==='terms'){
  <section class="legal-copy">
    <p>Diese lokale VAG-Demo dient zum Ausprobieren der Galerie. Kauf, Leihe, Zahlung, Abholung und Rückgabe sind simuliert. Gib für Tests ausschließlich fiktive Daten ein.</p>
    <h2>Abholung und Rückgabe bei Leihen</h2>
    <p>Für Abholung und Rückgabe sind Montag bis Freitag vorgesehen. Österreichweite Feiertage sind ausgenommen. Bei neuen Leihen holt der Kunde das Kunstwerk einen Kalendertag vor dem Mietbeginn in der Galerie ab und gibt es einen Kalendertag nach dem letzten Mietende wieder zurück. Die Abholung ist frühestens am Tag nach der Buchung möglich. Bei bereits gebuchten Leihen mit einem Termin am Wochenende oder an einem Feiertag rückt die Abholung auf den vorherigen und die Rückgabe auf den nächsten zulässigen Tag.</p>
    <p>Bei einer direkten Anschlussleihe bleibt das Werk bis zum Ende dieser Leihe beim Kunden. Abholung und Rückgabe finden persönlich in der Galerie zwischen 08:00 und 17:00 Uhr statt. Die Termine stehen nach der Zahlung in „Meine Bestellungen“.</p>
  </section>
}
@else if (page === 'account-create' && newRole === 'CUSTOMER') {
  <vag-admin-customer-form [saving]="customerCreationPending" (saved)="saveCustomerAccount($event)" (cancelled)="load(kind)" />
}
@else if (page === 'profile' && (!user || (ownProfileOverview && !profileEditing))) {
  @if (profileOverviewData; as profile) {
    <vag-customer-profile-overview [profile]="profile" [role]="profileOverviewRole ?? 'Customer'" [saving]="profileSaving"
      (editRequested)="startProfileEdit()" (passwordRequested)="openPassword()" />
  } @else if (error) {
    @if (user) {
      <div class="entry-actions"><button type="button" (click)="openProfile()">Erneut laden</button></div>
    }
  } @else {
    <p class="profile-loading" role="status">Profil wird geladen …</p>
  }
}
@else if(page==='edit'||page==='profile'||page==='password'||page==='newsletter'||page==='account-create'||page==='contact'||page==='password-help'||page==='registration-confirmation'||page==='reset'){
@if (page === 'reset' && employeeInvitation) {
  <p>Lege dein persönliches Passwort fest. Damit bestätigst du deine E-Mail-Adresse und aktivierst dein Mitarbeiterkonto.</p>
  @if (error) { <a routerLink="/registration-confirmation">Neuen Bestätigungslink anfordern</a> }
}
<form #editor="ngForm" [class.profile-editor]="ownProfileOverview" (ngSubmit)="save()">
  @for (field of fields; track field.key) {
    @let missing = editingAccount && editor.submitted && accountFieldIsMissing(field.key);
    @if (kind === 'artworks' && field.key === 'size') {
      <vag-artwork-size-input name="size" [(ngModel)]="draft.size" required />
    } @else {
    <label>{{field.label}}
      @if (field.key === 'artistId') {
        <select name="artistId" [(ngModel)]="draft.artistId" required>
          <option [ngValue]="null">Bitte auswählen</option>
          @for (artist of artists; track artist.artistId) {
            <option [ngValue]="artist.artistId">{{artist.fullName}}</option>
          }
        </select>
      } @else if (field.options; as options) {
        <select [name]="field.key" [(ngModel)]="draft[field.key]">
          @if (field.key !== 'availabilityStatus') {
            <option [ngValue]="null">Keine Angabe</option>
          }
          @for (option of options; track option.value) {
            <option [ngValue]="option.value">{{option.label}}</option>
          }
        </select>
      } @else if (field.type === 'textarea' || ['description','bio','message'].includes(field.key)) {
        <textarea [name]="field.key" [(ngModel)]="draft[field.key]" [required]="!!field.required"
          [attr.maxlength]="field.maxLength ?? null"></textarea>
      } @else {
        <input [name]="field.key" [(ngModel)]="draft[field.key]"
          [type]="field.type === 'currency' ? 'text' : field.type || 'text'"
          [attr.inputmode]="field.type === 'currency' ? 'decimal' : null"
          [required]="editingAccount || !!field.required" [attr.maxlength]="field.maxLength ?? null"
          [disabled]="ownProfileOverview && profileSaving"
          [class.account-edit-field-missing]="missing"
          [attr.aria-invalid]="missing ? 'true' : null"
          [attr.aria-describedby]="missing ? 'account-edit-required-message' : null">
      }
    </label>
    }
    @if (page === 'edit' && kind === 'artists' && admin && field.key === 'email') {
      <label class="artist-contact-visibility">
        <input type="checkbox" name="contactPublic" [(ngModel)]="draft.contactPublic">
        Telefon und E-Mail im öffentlichen Steckbrief anzeigen
      </label>
    }
  }
@if(page==='contact'||page==='newsletter'){<label>Bilder (maximal 5)<input type="file" accept="image/png,image/jpeg" multiple (change)="contactFiles($event)"></label>}@if(page==='password'||page==='reset'){<label>Passwort wiederholen<input name="confirmation" type="password" [(ngModel)]="confirmation" required></label>}
@if(page==='edit'){
  @if (kind === 'artworks') {
    <vag-artwork-image-editor [artworkId]="editId" [saving]="busy" [canEditGalleryThumbnail]="admin"
      [galleryThumbnailUrl]="draft.galleryThumbnailUrl ?? null" (selectionChange)="artworkImageChanges = $event" />
  } @else {
    <label>Bild<input type="file" accept="image/png,image/jpeg" (change)="selectFile($event)"></label>
  }
}
@if(page==='profile'&&!accountId&&!ownProfileOverview){<button type="button" (click)="openPassword()">Passwort ändern</button>}@if(page==='newsletter'){
   <button type="button" (click)="newsletterPreview=!newsletterPreview">{{newsletterPreview?'Vorschau schließen':'Vorschau anzeigen'}}</button>
   @if(newsletterPreview){<section class="newsletter-preview" aria-label="Newsletter-Vorschau"><h2>{{draft.titel}}</h2><p>{{draft.description}}</p></section>}
 }
  <button [disabled]="(!editingAccount && editor.invalid) || busy || (page === 'profile' && profileSaving)">{{page === 'reset' && employeeInvitation ? 'Konto bestätigen und Passwort festlegen' : 'Speichern'}}</button>
  <button type="button" [disabled]="(page === 'profile' && profileSaving) || (page === 'password' && profileOverviewRole !== null && busy)" (click)="cancelEditor()">Abbrechen</button>
  @if (editingAccount && editor.submitted && hasMissingAccountFields) {
    <p id="account-edit-required-message" class="account-edit-required-message" role="alert">Bitte füllen Sie alle Pflichtfelder aus.</p>
  }
 </form>}
@else if(page==='newsletters'){<button (click)="newNewsletter()">Newsletter erstellen</button>@for(news of items;track news.id){<article><h2>{{news.titel}}</h2><p>{{news.description}}</p><button (click)="sendNewsletter(news.id)">An Abonnenten senden</button></article>}}
@else if (page === 'accounts') {
  @if (accessPolicyLoaded && !registrationAllowed) { <p role="status">Demo-Limit von 10 Konten erreicht.</p> }
  <button type="button" [disabled]="accessPolicyLoaded && !registrationAllowed" (click)="createAccount('CUSTOMER')">Kunde anlegen</button>
  <button type="button" [disabled]="accessPolicyLoaded && !registrationAllowed" (click)="createAccount('EMPLOYEE')">Mitarbeiter anlegen</button>
  <button type="button" [disabled]="accessPolicyLoaded && !registrationAllowed" (click)="createAccount('ADMIN')">Administrator anlegen</button>
  <table>
    <thead><tr><th>Benutzername</th><th>E-Mail</th><th>Rollen</th><th>Status</th><th>Aktionen</th></tr></thead>
    <tbody>
      @for (account of items; track account.id) {
        <tr>
          <td>{{account.username}}</td><td>{{account.email}}</td><td>{{account.roles.join(', ')}}</td>
          <td>{{account.unlocked ? 'Aktiv' : 'Gesperrt'}}</td>
          <td>
            <button type="button" (click)="openProfile(account)">Bearbeiten</button>
            <button type="button" [disabled]="account.username === user.username" (click)="lock(account)">
              {{account.unlocked ? 'Sperren' : 'Entsperren'}}
            </button>
            <button type="button" class="delete-button" [disabled]="account.username === user.username" (click)="deleteAccount(account)">Löschen</button>
            <button type="button" [disabled]="!account.unlocked || account.activationPending || passwordDeliveryPending"
                    (click)="sendGeneratedPassword(account)">Kennwort erstellen</button>
          </td>
        </tr>
      }
    </tbody>
  </table>
}
@else if(page==='imprint'){
  <section class="legal-copy">
    <p><strong>Demo-Muster für die lokale Entwicklungsumgebung</strong></p>
    <dl>
      <dt>Projekt</dt><dd>Virtual Art Gallery</dd>
      <dt>Betreiber</dt><dd>[Freizugebende Betreiberbezeichnung]</dd>
      <dt>Anschrift</dt><dd>[Freizugebende Anschrift]</dd>
      <dt>Kontakt</dt><dd>[Freizugebende Kontaktangabe]</dd>
    </dl>
  </section>
}
@else if(page==='privacy'){
  <section class="legal-copy">
    <p><strong>Datenschutzhinweis für die lokale VAG-Demo</strong> · Version Demo-1</p>
    <p>Verwende fiktive Namen, Adressen und E-Mail-Adressen. Zur Erprobung der Funktionen speichert die lokale Datenbank Angaben zu deinem Testkonto, deine Bestellungen und die Bestätigung dieses Hinweises.</p>
    <p>Passwörter werden als BCrypt-Hashes gespeichert. Der Browser hält die Anmeldesitzung im Sitzungsspeicher. Der lokale Test-Mailserver Mailpit nimmt Registrierungs-, Kontakt- und Reset-Nachrichten entgegen.</p>
    <p>Für Gäste verwendet die Galerie ein Cookie mit einer zufälligen Browserkennung, um pro Werk eine Stimme wiederzuerkennen. Das Cookie gilt ein Jahr. Die Gastbewertungen werden ohne Kontozuordnung gespeichert. Die öffentliche Galerie zeigt ihren Durchschnitt und ihre Anzahl. Gastfavoriten bleiben im Browser-Speicher.</p>
    <p>Für angemeldete Kunden speichert die Datenbank pro Konto und Kunstwerk die aktuelle Sternbewertung, den Favoritenstatus und ob die Person die Details geöffnet, Sterne vergeben oder das Werk als Favorit gespeichert hat. Admins und Mitarbeitende sehen daraus berechnete Gesamtzahlen in der Galerie und in den Werkdetails. Beim Löschen des Kontos werden diese Zuordnungen gelöscht.</p>
    <p>Im Checkout wählst du einen Testausgang. Die Demo erfasst keine Karten- oder Bankdaten.</p>
  </section>
}
@else if(page==='faq'){
  <section class="faq">
    <details><summary>Wie kann ich Kunstwerke entdecken?</summary><p>Die Galerie lässt sich nach Kauf- oder Leihmöglichkeit und Technik filtern. Die Künstleransicht zeigt die Werke eines Ateliers.</p></details>
    <details><summary>Wie funktioniert die Demo-Zahlung?</summary><p>Nach der Anmeldung kannst du Werke zum Warenkorb hinzufügen. Der Checkout bietet Testfälle für genehmigte und abgelehnte Zahlungen. Es wird kein Geld abgebucht.</p></details>
    <details><summary>Wie ändere ich mein Passwort?</summary><p>Im Profil kannst du dein Passwort ändern. Wenn du keinen Zugriff auf dein Konto hast, fordere im Anmeldefenster einen Reset-Link an.</p></details>
  </section>
}
@else if(page==='news'||page==='staff-news'){<vag-news [staff]="page==='staff-news'" />}
@else if(page==='checkout'){
  @if (customer) { <vag-deposit-notices /> }
  @if (restoringCart) {
    <p role="status">Deine Auswahl wird geladen …</p>
  } @else {
    @if (customer && guestSelection.length) {
      <button type="button" (click)="restoreGallerySelection()" [disabled]="checkoutPending || rentalPending">Auswahl übernehmen</button>
    }
    <vag-checkout [lines]="cart" [pending]="checkoutPending || rentalPending" [result]="checkoutResult"
      (removeLine)="removeFromCart($event)" (setRental)="setCartRentalPeriod($event)" (editRental)="editCartRentalPeriod($event)"
      (submit)="checkout($event)" (history)="loadOrders(false)" (continueRental)="continueRental($event)" />
  }
}
@else if(page==='orders'||page==='staff-orders'){
  @if (focusedStaffOrderId !== null) {
    <div class="entry-actions">
      <a routerLink="/dashboard">Zurück zum Dashboard</a>
      <a routerLink="/staff-orders">{{navigationRole === 'employee' ? 'Alle offenen Vorgänge' : 'Alle Bestellungen'}}</a>
    </div>
  }
  <vag-order-history [orders]="orders" [pending]="checkoutPending || rentalPending" [staff]="page==='staff-orders'"
    [employee]="page==='staff-orders' && navigationRole==='employee'" [admin]="page==='staff-orders' && admin" [focusedOrderId]="focusedStaffOrderId" [completedOrder]="completedOrder"
    (update)="updateOrder($event)" (rentalUpdate)="updateRental($event)" (continueRental)="continueRental($event)" />
}
@else {
@let showAcquireSlot = artworkList && (!user || customer);
<div [class.gallery-search-row]="showAcquireSlot">
  <input aria-label="Suchen" placeholder="Suchen …" [(ngModel)]="search">
  @if (showAcquireSlot) {
    <button type="button" class="gallery-acquire" [class.gallery-acquire-hidden]="!hasGallerySelection"
            (click)="acquireSelectedWorks()">
      <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"
           stroke-linecap="round" stroke-linejoin="round" aria-hidden="true" focusable="false">
        <path d="M2 3h3l3 11h11l3-8H6" />
        <circle cx="9" cy="19" r="1.5" />
        <circle cx="18" cy="19" r="1.5" />
      </svg>
      <span>Zum Warenkorb <span class="gallery-acquire-count">({{gallerySelectionCount}})</span></span>
    </button>
  }
</div>
@let filteredArtist = page === 'artworks' ? galleryArtist : null;
@if (staff || filteredArtist) {
  <div class="gallery-actions">
    @if (staff) {
      <button type="button" (click)="edit()">{{page==='artists'?'Künstler anlegen':'Kunstwerk anlegen'}}</button>
    }
    @if (filteredArtist) {
      <button type="button" (click)="select(filteredArtist)">Zum Künstler</button>
    }
  </div>
}
@if (artworkList) {
  @if (customer && customerInteractions.loadState() === 'error') {
    <p role="alert">Deine Bewertungen und Favoriten konnten nicht geladen werden.</p>
    <button type="button" (click)="customerInteractions.load()">Erneut laden</button>
  }
  <div class="gallery-filters">
    <label>Verfügbarkeit<select [(ngModel)]="availability">
      <option value="">Alle Kunstwerke</option><option value="BUYING">Kaufen</option><option value="RENTING">Mieten</option>
    </select></label>
    <label>Technik<select [(ngModel)]="technique">
      <option value="">Alle Techniken</option>@for(value of techniques;track value){<option [value]="value">{{value}}</option>}
    </select></label>
    <label>Maße<select [(ngModel)]="sizeFilter">
      <option value="">Alle Maße</option>@for(size of artworkSizes;track size){<option [value]="size">{{size}}</option>}
    </select></label>
    <label>Preis bis (EUR)<input type="number" min="0" [(ngModel)]="maxPrice"></label>
    <label>Sortieren<select [(ngModel)]="gallerySort">
      <option value="">Standard</option><option value="title">Titel A bis Z</option>
      <option value="price-asc">Preis aufsteigend</option><option value="price-desc">Preis absteigend</option>
      @if (!staff) {
        <option value="rating-asc">{{ customer ? 'Eigene Bewertung' : 'Bewertung' }} aufsteigend</option>
        <option value="rating-desc">{{ customer ? 'Eigene Bewertung' : 'Bewertung' }} absteigend</option>
      }
    </select></label>
  </div>
  @if (staff) {
    <ng-container [ngTemplateOutlet]="statisticsStatus" />
  }
}
<section class="grid" [class.artist-grid]="page === 'artists'">
  @for (item of filtered; track item.artworkId ?? item.artistId) {
    @let isArtwork = item.artworkId != null;
    <article [class.artwork-card]="isArtwork" [attr.data-artist-id]="isArtwork ? null : item.artistId"
             [attr.data-artwork-id]="isArtwork ? item.artworkId : null" tabindex="-1">
      <ng-template #managementActions>
        <div class="actions gallery-card-actions">
          <button type="button" (click)="edit(item)">Bearbeiten</button>
          <button type="button" class="delete-button" (click)="remove(item)">Löschen</button>
        </div>
      </ng-template>
      <div class="gallery-card-content">
        <button class="image-button" (click)="select(item)" aria-label="Details ansehen">
          <img loading="lazy" decoding="async" [src]="picture(item, true)"
            (error)="useImageFallback($event, item)" [alt]="item.title || item.fullName">
        </button>
        <h2>{{item.title || item.fullName}}</h2>
        @if (!isArtwork) {
          <p>{{item.description || item.bio}}</p>
        }
      </div>
      @if (item.artworkId != null) {
        @let artist = item.artistName?.trim();
        @let year = artworkYear(item.creationDate);
        <div class="artwork-card-details">
          @if (artist || year) {
            <p class="artwork-card-credit">
              @if (artist) { <span class="artwork-card-artist">{{artist}}</span> }
              {{artist && year ? ' ' : ''}}@if (year) {
                <span class="artwork-card-year">{{year}}</span>
              }
            </p>
          }
          @if (item.description?.trim(); as description) { <p>{{description}}</p> }
        </div>
        @if (staff) {
          <div class="artwork-card-statistics">
            @if (artworkStatistics.get(item.artworkId); as statistics) {
              <vag-artwork-statistics [statistics]="statistics" />
            }
          </div>
          <ng-container [ngTemplateOutlet]="managementActions" />
        } @else {
          <div class="artwork-card-reactions">
            <vag-artwork-rating [artworkId]="item.artworkId" [artworkTitle]="item.title" [customer]="customer" />
            <vag-artwork-favorite [artworkId]="item.artworkId" [customer]="customer" />
          </div>
        }
        @let canBuy = item.availabilityStatus === 'BUYING' || item.availabilityStatus === 'BOTH';
        @let canRent = item.availabilityStatus === 'RENTING' || item.availabilityStatus === 'BOTH';
        <div class="artwork-card-availability">
          @if (item.bookingStatus === 'SOLD' || item.bookingStatus === 'RENTED') {
            <p><strong>Verfügbarkeit:</strong></p>
            <p>{{item.bookingStatus === 'SOLD' ? 'Kunstwerk wurde verkauft' : 'Kunstwerk wurde vermietet'}}</p>
          } @else if (navigationRole === 'employee' && (canRent || canBuy)) {
            <p><strong>Für Kunden verfügbar:</strong></p>
            <div class="artwork-card-options gallery-card-actions availability-only">
              @if (canRent) { <button type="button" disabled>Mieten</button> }
              @if (canBuy) { <button type="button" disabled>Kaufen</button> }
            </div>
          } @else if (!admin || (!canBuy && !canRent)) {
            @let selection = selectedOrderType(item.artworkId);
            <p><strong>Verfügbarkeit:</strong></p>
            <div class="artwork-card-options gallery-card-actions">
              @if (canRent) {
                <button type="button" [attr.aria-pressed]="selection === 'RENTING'" [disabled]="gallerySelectionPending"
                        (click)="toggleGallerySelection(item, 'RENTING')">Mieten</button>
              }
              @if (canBuy) {
                <button type="button" [attr.aria-pressed]="selection === 'BUYING'" [disabled]="gallerySelectionPending"
                        (click)="toggleGallerySelection(item, 'BUYING')">Kaufen</button>
              }
              @if (!canBuy && !canRent) { <p>Nicht verfügbar</p> }
            </div>
          }
        </div>
      } @else {
        <button class="artist-works-button" (click)="artistWorks(item)">Kunstwerke ansehen</button>
        @if (staff) {
          <ng-container [ngTemplateOutlet]="managementActions" />
        }
      }
    </article>
  }
</section>
@if (!filtered.length) {
  <p>{{busy ? 'Daten werden geladen …' : page === 'favorites' ? 'Keine passenden Favoriten vorhanden.' : 'Keine passenden Einträge vorhanden.'}}</p>
}}
</main><footer>Virtual Art Gallery <a href="#/faq" (click)="$event.preventDefault();page='faq'">FAQ</a> <a href="#/imprint" (click)="$event.preventDefault();page='imprint'">Impressum</a> <a href="#/privacy" (click)="$event.preventDefault();page='privacy'">Datenschutz</a>
@if (!user) {
  <a routerLink="/login">Anmelden</a>
  @if (registrationAllowed) { <a routerLink="/register">Registrieren</a> }
}
<form class="footer-newsletter" #subscription="ngForm" (ngSubmit)="subscribe()">
  <label for="footer-newsletter-email">Newsletter abonnieren</label>
  <input id="footer-newsletter-email" type="email" name="subscriptionEmail" [(ngModel)]="subscriptionEmail" required placeholder="E-Mail-Adresse">
  <button [disabled]="subscription.invalid">Abonnieren</button>
</form>
@if (page === 'home' && !user && demoAccounts.length) {
  <aside class="demo-access" aria-label="Demo-Benutzernamen">
    @for (account of demoAccounts; track account.role) {
      <p>{{account.role}} · {{account.username}}</p>
    }
  </aside>
}
</footer></div>
@if(selected){<div class="detail-backdrop book-backdrop" (click)="closeDetails()"><section class="detail book-detail" [class.artwork-detail]="selected.artworkId != null" [class.artist-detail]="selected.artworkId == null" role="dialog" aria-modal="true" [attr.aria-label]="selected.artworkId != null ? 'Werkdetails' : 'Künstlerdetails'" (click)="$event.stopPropagation()">
  <div class="book-close-actions">
    @if (selected.artworkId == null) {
      <button class="book-toolbar-action artist-overview-action" type="button"
              (click)="returnToArtistOverview(selected.artistId)">Zurück zur Künstlerübersicht</button>
    } @else {
      <button class="book-toolbar-action artwork-overview-action" type="button"
              (click)="returnToArtworkOverview(selected.artworkId)">Zurück zur Kunstwerkübersicht</button>
    }
    <button class="book-close-action" type="button" aria-label="Schließen" (click)="closeDetails()">×</button>
  </div>
  <div class="detail-body">
  <div class="book-toolbar">
    @if (selected.artworkId != null) {
      @if (selected.artistId != null) {
        <button class="book-toolbar-action" type="button" [disabled]="artistLinkLoading"
                (click)="openArtworkArtist(selected.artistId)">Zum Künstler</button>
      }
      @if (!staff) {
        <div class="artwork-reactions">
          <vag-artwork-rating [artworkId]="selected.artworkId" [artworkTitle]="selected.title" [customer]="customer" />
          <vag-artwork-favorite [artworkId]="selected.artworkId" [customer]="customer" />
        </div>
      }
      @if (artistLinkError) {
        <span class="artwork-artist-link-error" role="alert">Der Künstler konnte nicht geladen werden.</span>
      }
    } @else {
      <button class="book-toolbar-action" type="button" (click)="artistWorks(selected); closeDetails()">Kunstwerke ansehen</button>
    }
  </div>
  @if (selected.artworkId != null) {
    <vag-artwork-image-viewer [artworkId]="selected.artworkId" [title]="selected.title" [size]="selected.size"
      [primarySource]="picture(selected)" [gallerySource]="picture(selected, true)" [customer]="customer"
      (imageError)="useImageFallback($event, selected)" />
  } @else {
    <div class="artist-portrait">
      <img [src]="picture(selected)" (error)="useImageFallback($event, selected)" [alt]="selected.fullName">
    </div>
  }
  <div class="book-detail-panel" tabindex="0" role="region"
       [attr.aria-label]="selected.artworkId != null ? 'Werkangaben' : 'Künstlersteckbrief'">
@if (selected.artworkId != null) {
  <vag-artwork-details [artwork]="selected" [showEmpty]="!!admin" />
} @else {
  <h2>{{selected.fullName}}</h2>
  @if (artistProfile; as profile) {
    <dl class="artist-profile" aria-label="Steckbrief">
      @for (field of artistProfileFields; track field.key) {
        @let text = profile[field.key]?.trim();
        @let value = text && field.commaSeparated ? formatProfileList(text) : text;
        @let hasValue = !!value && value !== '-' && value !== '–' && value !== '—';
        @if (admin || hasValue) {
          <div [class.artist-profile-stacked]="field.stacked">
            <dt>{{field.label}}:</dt>
            <dd>{{hasValue ? (field.type === 'date' ? (value | date:'d. MMMM y') : value) : '–'}}</dd>
          </div>
        }
      }
    </dl>
  } @else if (artistProfileError) {
    <p role="alert">Der Steckbrief konnte nicht geladen werden.</p>
  } @else {
    <p role="status">Steckbrief wird geladen …</p>
  }
}</div></div></section></div>}
}`})
class App {
 private readonly artworkRatings = inject(ArtworkRatingsService);
 private readonly artworkFavorites = inject(ArtworkFavoritesService);
 protected readonly customerInteractions = inject(CustomerArtworkInteractions);
 protected artworkStatistics = new Map<number, ArtworkStatistics>();
 protected artworkStatisticsState: 'idle' | 'loading' | 'ready' | 'error' = 'idle';
 private artworkStatisticsRequest?: import('rxjs').Subscription;
 artworkImageChanges: ArtworkImageChanges = {files: [], removedImageIds: [], galleryThumbnail: null};
 readonly artistProfileFields = artistFields;
 galleryArtist: GalleryArtist | null = null;
 private artistOverviewPosition: ArtistOverviewPosition | null = null;
 private artworkOverviewPosition: ArtworkOverviewPosition | null = null;
 artistProfile: Record<string, string | null> | null = null;
 artistProfileError = false;
 private artistProfileRequest?: import('rxjs').Subscription;
 artistLinkLoading = false;
 artistLinkError = false;
 private artistLinkRequest?: import('rxjs').Subscription;
 sizeFilter = '';
 maxPrice: number | null = null;
 private listRequest?: import('rxjs').Subscription;
 private loginRequest?: import('rxjs').Subscription;
 private accountProfileRequest?: import('rxjs').Subscription;
 profileSaving = false;
 profileOverviewData: AccountProfile | null = null;
 profileEditing = false;
 passwordDeliveryPending = false;
 employeeInvitation = false;
 private passwordResetToken = '';
 activationToken = '';
 protected restoringSession = false;
 private expiryTimer?: number;
 private readonly inactivityLimitMs = 30 * 60 * 1000;

 private recordActivity(): void {
   if (this.expiryTimer !== undefined) window.clearTimeout(this.expiryTimer);
   if (this.user) this.expiryTimer = window.setTimeout(() => this.expireSession(), this.inactivityLimitMs);
 }

  private setSessionUser(user: unknown): void {
    this.user = user;
    if (this.customer && !this.staff) {
      this.customerInteractions.start();
      if (this.selected?.artworkId != null) this.customerInteractions.view(this.selected.artworkId);
    } else {
      this.customerInteractions.clear();
    }
    if (this.staff && this.gallerySort.startsWith('rating-')) this.gallerySort = '';
    if (this.staff && this.artworkList) this.loadArtworkStatistics();
    else this.clearArtworkStatistics();
    this.recordActivity();
  }

 private expireSession(): void {
   this.endSession();
   this.message = 'Deine Sitzung ist abgelaufen. Bitte melde dich erneut an.';
   this.page = 'login';
 }

 private endSession(redirect = true): void {
   window.clearTimeout(this.expiryTimer);
   this.loginRequest?.unsubscribe();
   this.accountProfileRequest?.unsubscribe();
   this.listRequest?.unsubscribe();
   this.busy = false;
   this.items = [];
   this.draft = {};
   this.fields = [];
   this.accountId = null;
   this.profileOverviewData = null;
   this.profileEditing = false;
   this.closeDetails();
   this.cart = [];
   this.restoringCart = false;
   this.orders = [];
   this.checkoutResult = null;
   this.checkoutPending = false;
   this.checkoutRequestId = null;
   sessionStorage.removeItem('vag-token');
   this.user = null;
   this.clearArtworkStatistics();
    this.customerInteractions.clear();
   this.password = '';
   this.message = '';
   if (redirect) this.load('artworks');
 }

 private openPasswordReset(resetToken: string): void {
   this.passwordResetToken = resetToken;
   this.draft = {};
   this.confirmation = '';
   this.fields = [{key:'password', label:'Neues Passwort (mindestens 8 Zeichen)', type:'password', required:true}];
   this.page = 'reset';
 }

 confirmAccount(): void {
   if (!this.activationToken || this.busy) return;
   this.busy = true;
   this.error = '';
   this.http.post('/api/public/activate', {token:this.activationToken}).subscribe({
     next: () => {
       this.activationToken = '';
       void this.router.navigate(['login'], {replaceUrl:true, state:{accountConfirmed:true}});
     },
     error: () => {
       this.busy = false;
       this.error = 'Der Link ist ungültig oder abgelaufen. Fordere auf der Anmeldeseite einen neuen Link an.';
     }
   });
 }

 private changeOwnPassword(): void {
   const {oldPassword, newPassword} = this.draft;
   if (typeof newPassword !== 'string' || newPassword.length < 8 || new TextEncoder().encode(newPassword).length > 72) {
     this.error = 'Das neue Passwort muss mindestens 8 Zeichen haben und darf höchstens 72 UTF-8-Bytes lang sein.';
     return;
   }
   if (newPassword !== this.confirmation) {
     this.error = 'Die Passwörter stimmen nicht überein.';
     return;
   }

   this.busy = true;
   this.message = '';
   this.http.post('/api/profile/password', {oldPassword, newPassword})
     .pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
       next: () => {
         this.busy = false;
         this.draft = {};
         this.confirmation = '';
         this.endSession(false);
         this.page = 'login';
         this.message = 'Das Passwort wurde geändert. Melde dich mit dem neuen Passwort an.';
       },
       error: (response: {status: number}) => {
         this.busy = false;
         if (response.status === 401) return;
         this.error = response.status === 400 ? 'Das bisherige Passwort konnte nicht bestätigt werden.'
           : 'Das Passwort konnte nicht geändert werden. Versuche es erneut.';
       }
     });
 }

 private completePasswordReset(): void {
   if (this.busy || !this.passwordResetToken) return;
   if (typeof this.draft.password !== 'string' || this.draft.password.length < 8 || new TextEncoder().encode(this.draft.password).length > 72) {
     this.error = 'Das Passwort muss mindestens 8 Zeichen haben und darf höchstens 72 UTF-8-Bytes lang sein.';
     return;
   }
   if (this.draft.password !== this.confirmation) {
     this.error = 'Die Passwörter stimmen nicht überein.';
     return;
   }
   const endpoint = this.employeeInvitation ? '/api/public/employee-activation' : '/api/public/password-reset';
   this.busy = true;
   this.http.post(endpoint, {token:this.passwordResetToken, password:this.draft.password}).subscribe({
     next: () => {
       this.busy = false;
       this.passwordResetToken = '';
       this.draft = {};
       this.confirmation = '';
       this.endSession(false);
       void this.router.navigate(['login'], {replaceUrl:true, state:this.employeeInvitation ? {accountConfirmed:true} : {passwordResetComplete:true}});
     },
     error: () => { this.busy = false; this.error = 'Der Link ist ungültig oder abgelaufen. Fordere bei Bedarf einen neuen Link an.'; }
   });
 }

 private checkoutRequestId: string | null = null;
 cart: CartItem[] = [];
 guestSelection = readGuestSelection();
 restoringCart = false;
 orders: OrderView[] = [];
 completedOrder: number | null = null;
 get focusedStaffOrderId(): string | null {
   return this.page === 'staff-orders' ? this.route.snapshot.queryParamMap.get('order') : null;
 }
 checkoutPending = false;
 checkoutResult: CheckoutResult | null = null;
 rentalPending = false;
 get customer(): boolean { return !this.staff && this.hasRole('CUSTOMER'); }
 get staff(): boolean { return this.hasRole('ADMIN') || this.hasRole('EMPLOYEE'); }
 get employee(): boolean { return this.hasRole('EMPLOYEE'); }
 get navigationRole(): NavigationRole {
   if (this.admin) return 'admin';
   if (this.staff) return 'employee';
   return this.customer ? 'customer' : 'visitor';
 }

 protected readonly navigationPages = mainNavigationPages;
 protected gallerySelectionPending = false;
 get artworkList(): boolean { return this.page === 'artworks' || this.page === 'favorites'; }

 get hasGallerySelection(): boolean {
   if (this.customer) return this.cart.length > 0 || this.guestSelection.length > 0;
   return !this.user && this.guestSelection.length > 0;
 }

 get gallerySelectionCount(): number {
   if (!this.customer) return this.guestSelection.length;
   const selectedIds = new Set(this.cart.map(line => line.artworkId));
   for (const line of this.guestSelection) selectedIds.add(line.artworkId);
   return selectedIds.size;
 }

 selectedOrderType(artworkId: number): OrderType | undefined {
   const selection = this.customer ? this.cart : this.user ? [] : this.guestSelection;
   return selection.find(item => item.artworkId === artworkId)?.type;
 }

 toggleGallerySelection(artwork: ArtworkOffer, type: OrderType): void {
   if (!artworkIsBookable(artwork, type)) return;
   if (this.restoringSession || (this.user && !this.customer)) return;
   if (this.checkoutPending || this.rentalPending || this.restoringCart || this.gallerySelectionPending) return;

   this.error = '';
   const selection = this.customer ? this.cart : this.guestSelection;
   const selectedType = this.selectedOrderType(artwork.artworkId);
   if (!selectedType && selection.length >= CART_LIMIT) {
     this.error = 'Du kannst höchstens 20 Werke auswählen.';
     return;
   }
   if (selectedType === type) {
     if (this.customer) this.setCart(this.cart.filter(line => line.artworkId !== artwork.artworkId));
     else this.setGuestSelection(this.guestSelection.filter(line => line.artworkId !== artwork.artworkId));
     return;
   }
   const user = this.user;
   this.gallerySelectionPending = true;
   this.loadArtworkBookings().pipe(takeUntilDestroyed(this.destroyRef), finalize(() => this.gallerySelectionPending = false))
     .subscribe({
       next: bookings => {
         if (this.user !== user || !this.artworkList) return;
         this.applyArtworkBookings(bookings);
         if (!artworkIsBookable({...artwork, bookingStatus: bookings[artwork.artworkId] ?? 'AVAILABLE'}, type)) return;
         if (this.customer) {
           const items = this.cart.filter(line => line.artworkId !== artwork.artworkId);
           this.setCart([...items, createCartItem(artwork, type)]);
         } else {
           const items = this.guestSelection.filter(line => line.artworkId !== artwork.artworkId);
           this.setGuestSelection([...items, {artworkId: artwork.artworkId, type}]);
         }
       },
       error: () => { if (this.artworkList) this.error = 'Die Verfügbarkeit konnte nicht geprüft werden. Versuche es erneut.'; }
     });
 }

 private loadArtworkBookings(): Observable<ArtworkBookings> {
   return this.http.get<ArtworkBookings>('/api/public/artwork-bookings');
 }

 private applyArtworkBookings(bookings: ArtworkBookings): void {
   if (!this.artworkList || this.busy) return;
   for (const artwork of this.items) {
     artwork.bookingStatus = bookings[artwork.artworkId] ?? 'AVAILABLE';
   }
 }

 acquireSelectedWorks(): void {
   if (!this.hasGallerySelection || this.checkoutPending || this.rentalPending) return;
   this.message = '';
   if (this.customer) this.openCheckout();
   else this.openRegister();
 }

 private setGuestSelection(selection: CartSelection[]): void {
   this.guestSelection = selection;
   try {
     saveGuestSelection(selection);
   } catch {
     this.error = 'Die Auswahl konnte nicht im Browser gespeichert werden. Sie bleibt in diesem Tab verfügbar.';
   }
 }

 restoreGallerySelection(): void {
   if (!this.customer || !this.guestSelection.length || this.restoringCart || this.checkoutPending || this.rentalPending) return;
   const customer = this.user;
   this.error = '';
   this.restoringCart = true;
   this.http.get<ArtworkOffer[]>('/api/public/artworks').pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
     next: artworks => {
       if (this.user !== customer) return;
       this.restoringCart = false;
       const offers = new Map(artworks.map(artwork => [artwork.artworkId, artwork]));
       const items = [...this.cart];
       const remaining: CartSelection[] = [];
       let unavailable = false;
       for (const selection of this.guestSelection) {
         if (items.some(line => line.artworkId === selection.artworkId)) continue;
         const artwork = offers.get(selection.artworkId);
         if (!artwork || !artworkIsBookable(artwork, selection.type)) {
           unavailable = true;
         } else if (items.length >= CART_LIMIT) {
           remaining.push(selection);
         } else {
           items.push(createCartItem(artwork, selection.type));
         }
       }
       this.setCart(items);
       this.setGuestSelection(remaining);
       if (unavailable) this.message = 'Mindestens ein ausgewähltes Werk ist nicht mehr wie gewünscht verfügbar.';
       if (remaining.length) this.error = 'Der Warenkorb ist voll. Entferne ein Werk, um die restliche Auswahl zu übernehmen.';
     },
     error: () => {
       if (this.user !== customer) return;
       this.restoringCart = false;
       this.error = 'Die Auswahl konnte nicht geladen werden. Versuche es erneut.';
     }
   });
 }

 private hasRole(role: string): boolean {
   return !!this.user?.roles?.some((entry: string | {authority: string}) => {
     const name = typeof entry === 'string' ? entry : entry.authority;
     return name === role || name === 'ROLE_' + role;
   });
 }

 formatProfileList(value: string): string {
   return value.split(',').map(entry => entry.trim()).filter(Boolean).join('\n');
 }

 artworkYear(creationDate: string | null | undefined): string {
   const date = creationDate?.trim() ?? '';
   return /^\d{4}-\d{2}-\d{2}$/.test(date) ? date.slice(0, 4) : date;
 }

 openArtworkArtist(artistId: number): void {
   if (this.artistLinkLoading) return;
   this.artistLinkLoading = true;
   this.artistLinkError = false;
   this.artistLinkRequest = this.http.get<GalleryArtist[]>('/api/public/artists')
     .pipe(takeUntilDestroyed(this.destroyRef), finalize(() => this.artistLinkLoading = false))
     .subscribe({
       next: artists => {
         const artist = artists.find(entry => entry.artistId === artistId);
         if (artist) this.select(artist);
         else this.artistLinkError = true;
       },
       error: () => this.artistLinkError = true
     });
 }

 select(item: {artworkId?: number; artistId?: number}): void {
   this.artistLinkRequest?.unsubscribe();
   this.artistLinkError = false;
   this.artistProfileRequest?.unsubscribe();
   this.artistProfile = null;
   this.artistProfileError = false;
   this.artworkOverviewPosition = item.artworkId != null && this.artworkList ? {
     artworkId: item.artworkId,
     viewportTop: this.artworkCard(item.artworkId)?.getBoundingClientRect().top,
     scrollTop: window.scrollY
   } : null;
   this.selected = item;
    if (this.customer && !this.staff && item.artworkId != null) this.customerInteractions.view(item.artworkId);
   if (item.artworkId == null && item.artistId != null) {
     const profilePath = this.admin ? '/api/admin/artist-profiles/' : '/api/public/artists/';
     this.artistProfileRequest = this.http.get<Record<string, string | null>>(profilePath + item.artistId)
       .pipe(takeUntilDestroyed(this.destroyRef))
       .subscribe({
         next: profile => this.artistProfile = profile,
         error: () => this.artistProfileError = true
       });
   }
 }

 closeDetails(): void {
   this.artistLinkRequest?.unsubscribe();
   this.artistProfileRequest?.unsubscribe();
   this.artistProfile = null;
   this.selected = null;
   this.artworkOverviewPosition = null;
 }

 closeDetailsOnEscape(event: Event): void {
   if (!(event instanceof KeyboardEvent) || event.defaultPrevented || event.isComposing ||
       !this.selected) return;
   event.preventDefault();
   this.closeDetails();
 }

 private setCart(items: CartItem[]): void {
   this.cart = items;
   this.checkoutRequestId = null;
   this.checkoutResult = null;
 }

 private loadRentalQuote({artworkId, from, through}: CartRentalPeriod, continuationOnly: boolean) {
   const params: Record<string, string> = {from, through};
   if (continuationOnly) params['continuationOnly'] = 'true';
   return this.http.get<RentalQuote>('/api/orders/rental-quote/' + artworkId, {params});
 }

 private rentalAvailabilityMessage(status: number): string {
   return status === 409 ? 'Das Werk ist in diesem Zeitraum nicht verfügbar.'
     : 'Der Mietzeitraum konnte nicht geprüft werden. Prüfe deine Angaben und versuche es erneut.';
 }

 setCartRentalPeriod(period: CartRentalPeriod): void {
   if (!this.customer || this.checkoutPending || this.rentalPending) return;
   const line = this.cart.find(item => item.artworkId === period.artworkId && item.type === 'RENTING');
   if (!line) return;
   this.error = '';
   this.rentalPending = true;
   this.loadRentalQuote(period, line.continuationOnly === true).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
     next: quote => {
       this.rentalPending = false;
       if (this.cart.includes(line)) this.setCart(this.cart.map(item => item === line
         ? {...line, rentFrom: period.from, rentThrough: period.through, amount: quote.total, rentalQuote: quote}
         : item));
     },
     error: (response: {status: number}) => {
       this.rentalPending = false;
       if (this.page === 'checkout' && this.cart.includes(line)) this.error = this.rentalAvailabilityMessage(response.status);
     }
   });
 }

 editCartRentalPeriod(artworkId: number): void {
   if (!this.customer || this.checkoutPending || this.rentalPending) return;
   this.error = '';
   this.setCart(this.cart.map(line => line.artworkId === artworkId && line.type === 'RENTING'
     ? {...line, rentFrom: null, rentThrough: null, amount: 0, rentalQuote: undefined} : line));
 }

 openCheckout(): void {
   if (!this.customer) return;
   this.closeDetails();
   this.message = '';
   this.page = 'checkout';
   this.restoreGallerySelection();
 }

 continueRental(artworkId: number): void {
   if (!this.customer || this.checkoutPending || this.rentalPending) return;
   const origin = this.page;
   const items = this.cart.filter(line => line.artworkId !== artworkId);
   if (items.length >= CART_LIMIT) {
     this.error = 'Der Warenkorb ist voll. Entferne zuerst ein Werk.';
     return;
   }
   const customer = this.user;
   this.error = '';
   this.rentalPending = true;
   this.http.get<ArtworkOffer[]>('/api/public/artworks').pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
     next: artworks => {
       if (this.user !== customer) return;
       this.rentalPending = false;
       const artwork = artworks.find(entry => entry.artworkId === artworkId);
       if (this.page !== origin) return;
       if (!artwork || artwork.bookingStatus !== 'RENTED') {
         this.error = 'Für dieses Werk ist derzeit keine Anschlussleihe möglich.';
         return;
       }
       this.setCart([{...createCartItem(artwork, 'RENTING'), continuationOnly: true}, ...items]);
       this.openCheckout();
     },
     error: () => {
       if (this.user !== customer) return;
       this.rentalPending = false;
       if (this.page === origin) this.error = 'Die Anschlussleihe konnte nicht vorbereitet werden.';
     }
   });
 }

 removeFromCart(artworkId: number): void {
   if (this.checkoutPending || this.rentalPending) return;
   this.error = '';
   this.setCart(this.cart.filter(line => line.artworkId !== artworkId));
 }

 checkout(outcome: TestOutcome): void {
   if (!this.customer || !this.cart.length || this.checkoutPending || this.rentalPending || this.restoringCart) return;
   if (outcome !== 'CANCELLED' && this.cart.some(line => line.type === 'RENTING' && !line.rentalQuote)) return;
   this.error = '';
   this.checkoutPending = true;
   this.checkoutRequestId ??= crypto.randomUUID();
   const expectedTotal = this.cart.reduce((cents, line) => cents + Math.round(line.amount * 100), 0) / 100;
   const items = this.cart.map(({artworkId, type, rentFrom, rentThrough, continuationOnly}) =>
     ({artworkId, type, rentFrom, rentThrough, continuationOnly}));
   const requestId = this.checkoutRequestId;
   this.http.post<CheckoutResult>('/api/orders/checkout', {requestId, items, expectedTotal, outcome}).subscribe({
     next: result => {
       if (this.checkoutRequestId !== requestId) return;
       this.checkoutPending = false;
       this.checkoutResult = result;
       if (result.outcome !== 'DECLINED') {
         this.cart = [];
         this.checkoutRequestId = null;
       }
     },
     error: response => {
       if (this.checkoutRequestId !== requestId) return;
       this.checkoutPending = false;
       this.checkoutResult = null;
       this.error = response.status === 409
         ? 'Preis oder Verfügbarkeit haben sich geändert. Prüfe die Auswahl in der Galerie.'
         : response.status === 400 ? 'Prüfe die ausgewählten Mietzeiträume und Positionen.'
         : 'Der Demo-Checkout ist gerade nicht verfügbar.';
     }
   });
 }

 loadOrders(staff: boolean): void {
   this.completedOrder = null;
   this.message = '';
   this.page = staff ? 'staff-orders' : 'orders';
   this.orders = [];
   this.checkoutPending = true;
   const session = sessionStorage.getItem('vag-token');
   this.http.get<OrderView[]>(staff ? '/api/staff/orders' : '/api/orders').subscribe({
     next: orders => {
       if (sessionStorage.getItem('vag-token') !== session) return;
       this.orders = orders;
       this.checkoutPending = false;
     },
     error: () => { this.checkoutPending = false; this.error = 'Bestellungen konnten nicht geladen werden.'; }
   });
 }

 updateOrder(change: {id: number; action: StaffAction}): void {
   this.saveOrderChange(this.http.patch<OrderView>('/api/staff/orders/' + change.id, {action: change.action}),
     'Dieser Statuswechsel war nicht möglich.');
 }

 updateRental(change: RentalUpdate): void {
   const base = 'inspection' in change ? '/api/staff/orders/' : '/api/admin/orders/';
   const body = 'inspection' in change ? change.inspection : {};
   this.saveOrderChange(this.http.post<OrderView>(base + change.id + '/items/' + change.artworkId + '/' + change.action, body),
     'Die Änderung für dieses Kunstwerk konnte nicht gespeichert werden. Lade die Bestellübersicht erneut.');
 }

 private saveOrderChange(request: Observable<OrderView>, errorText: string): void {
   if (this.checkoutPending) return;
   this.error = '';
   this.checkoutPending = true;
   const token = sessionStorage.getItem('vag-token');
   request.subscribe({
     next: order => {
       if (sessionStorage.getItem('vag-token') !== token) return;
       const employeeView = this.employee && !this.admin;
       const closed = ['COMPLETED', 'CANCELLED', 'REJECTED', 'REFUNDED'].includes(order.status);
       if (employeeView && closed) {
         this.orders = this.orders.filter(previous => previous.id !== order.id);
         if (order.status === 'COMPLETED' && this.focusedStaffOrderId !== null) this.completedOrder = order.id;
         else this.message = 'Bestellung #' + order.id + ' wurde aus den offenen Bestellungen entfernt.';
       } else {
         this.orders = this.orders.map(previous => previous.id === order.id ? order : previous);
       }
       // Eine Abholung kann die Rückgabe einer Anschlussleihe freigeben, eine Rückgabe frühere Bestellungen schließen.
       if ((employeeView && (closed
           || order.items.some(line => line.type === 'RENTING' && line.handedOverAt && !line.pickupOn)))
           || (this.admin && order.status === 'CANCELLED' && order.items.some(line => line.rentalContinuation))) {
         this.http.get<OrderView[]>('/api/staff/orders').subscribe({
           next: orders => {
             if (sessionStorage.getItem('vag-token') === token && this.page === 'staff-orders') this.orders = orders;
           },
           error: () => this.error = 'Bitte aktualisiere die Bestellübersicht.'
         });
       }
       this.checkoutPending = false;
     },
     error: () => {
       if (sessionStorage.getItem('vag-token') !== token) return;
       this.checkoutPending = false;
       this.error = errorText;
     }
   });
 }

 http=inject(HttpClient);kind='artworks';items:any[]=[];artists:any[]=[];search='';error='';username='';password='';message='';user:any=null;busy=false;draft:Record<string,any>={};fields:Field[]=[];editId:number|null=null;file:File|null=null;confirmation='';accountId:number|null=null;subscriptionEmail='';newRole='CUSTOMER';attachments:File[]=[];newsletterPreview=false;selected:any=null;availability='';technique='';gallerySort='';

 private readonly router = inject(Router);
 private readonly route = inject(ActivatedRoute);
 private readonly location = inject(Location);
 private readonly destroyRef = inject(DestroyRef);
 private readonly injector = inject(Injector);
 private currentPage = '';
 private applyingRoute = false;
 get page(): string { return this.currentPage; }
 set page(value: string) {
   if (value === this.currentPage) return;
   this.artworkOverviewPosition = null;
   if (this.currentPage === 'artworks') this.artistOverviewPosition = null;
   if (this.currentPage === 'profile') {
     this.accountProfileRequest?.unsubscribe();
     this.profileOverviewData = null;
     this.profileEditing = false;
   }
   this.currentPage = value;
   this.error = '';
   if (!this.applyingRoute) void this.router.navigate([value]);
 }

 private routeTo(view: string): void {
   if (view === this.currentPage) return;
   this.applyingRoute = true;
   try {
     switch (view) {
       case 'artworks': case 'artists': this.load(view); break;
       case 'favorites':
         if (this.employee && !this.admin) this.openProtectedRoute(view);
         else this.load(view);
         break;
       case 'register': this.openRegister(); break;
       case 'contact': this.openContact(); break;
       case 'password-help': case 'registration-confirmation': this.openPasswordHelp(view); break;
       case 'home': case 'login': case 'news': case 'faq': case 'imprint': case 'privacy': case 'terms': this.page = view; break;
       case 'dashboard': case 'checkout': case 'orders': case 'staff-orders': case 'profile': case 'password':
       case 'staff-news': case 'newsletters': case 'accounts':
         this.page = view;
         if (this.user) this.openProtectedRoute(view);
         else if (!sessionStorage.getItem('vag-token')) {
           this.applyingRoute = false;
           this.page = 'login';
         }
         break;
       default:
         this.applyingRoute = false;
         this.load('artworks');
     }
   } finally {
     this.applyingRoute = false;
   }
 }

 private openProtectedRoute(view: string): void {
   switch (view) {
     case 'dashboard': if (!this.staff) this.load('artworks'); break;
     case 'checkout': if (this.customer) this.openCheckout(); else this.load('artworks'); break;
     case 'orders':
       if (this.employee && !this.admin) void this.router.navigate(['/staff-orders'], {replaceUrl: true});
       else if (this.customer) this.loadOrders(false);
       else this.load('artworks');
       break;
     case 'favorites':
       if (this.employee && !this.admin) void this.router.navigate(['/artworks'], {replaceUrl: true});
       break;
     case 'staff-orders': if (this.staff) this.loadOrders(true); else this.load('artworks'); break;
     case 'profile': this.openProfile(); break;
     case 'password': this.openPassword(); break;
     case 'newsletters': if (this.staff) this.loadNewsletters(); else this.load('artworks'); break;
     case 'staff-news': if (!this.staff) this.load('artworks'); break;
     case 'accounts': if (this.admin) this.loadAccounts(); else this.load('artworks'); break;
   }
 }

 registrationAllowed = false;
 accessPolicyLoaded = false;
 demoAccounts: DemoAccount[] = [];

 private refreshAccessPolicy(): void {
   this.http.get<{registrationAllowed: boolean; accounts: DemoAccount[]}>('/api/public/access-policy')
     .pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
       next: policy => {
         this.registrationAllowed = policy.registrationAllowed === true;
         this.demoAccounts = (policy.accounts ?? []).filter(
           account => account.role === 'Employee' || account.role === 'Customer'
         );
         this.accessPolicyLoaded = true;
         if (this.page === 'register' && !this.registrationAllowed) this.openRegister();
       },
       error: () => {
         this.accessPolicyLoaded = true;
         if (this.page === 'register') this.openRegister();
       }
     });
 }

 constructor() {
   this.refreshAccessPolicy();
   const resetComplete = this.router.currentNavigation()?.extras.state?.['passwordResetComplete'] === true;
   const token = this.route.snapshot.paramMap.get('token');
   if (token) {
     this.applyingRoute = true;
     if (this.route.snapshot.routeConfig?.path === 'activate/:token') {
       this.activationToken = token;
       this.page = 'activate';
       this.location.replaceState('/activate');
     } else {
       this.employeeInvitation = this.route.snapshot.routeConfig?.path === 'employee-activation/:token';
       this.openPasswordReset(token);
       this.location.replaceState(this.employeeInvitation ? '/employee-activation' : '/reset');
     }
     this.applyingRoute = false;
   } else {
     this.route.paramMap.pipe(takeUntilDestroyed(this.destroyRef)).subscribe(params =>
       this.routeTo(params.get('view') ?? 'artworks'));
   }
   if (resetComplete) this.message = 'Das Passwort wurde geändert.';
   if (this.router.currentNavigation()?.extras.state?.['accountConfirmed'] === true) {
     this.message = 'Dein Konto ist aktiviert. Du kannst dich jetzt anmelden.';
   }

   const events = new AbortController();
   this.destroyRef.onDestroy(() => { events.abort(); window.clearTimeout(this.expiryTimer); });
   window.addEventListener('vag:session-expired', () => this.expireSession(), {signal:events.signal});
   window.addEventListener('storage', event => {
     if (event.key === GUEST_SELECTION_KEY || event.key === null) this.guestSelection = readGuestSelection();
   }, {signal:events.signal});
   window.addEventListener('pointerdown', () => this.recordActivity(), {passive:true, signal:events.signal});
   window.addEventListener('keydown', () => this.recordActivity(), {signal:events.signal});
   merge(interval(5_000), fromEvent(document, 'visibilitychange')).pipe(
     filter(() => !document.hidden && !this.checkoutPending && this.customer && (
       (this.page === 'orders' && this.orders.length > 0) ||
       (this.page === 'checkout' && !!this.checkoutResult?.order))),
     exhaustMap(() => {
       const session = sessionStorage.getItem('vag-token');
       return this.http.get<OrderView[]>('/api/orders').pipe(
         filter(() => sessionStorage.getItem('vag-token') === session), catchError(() => EMPTY));
     }),
     takeUntilDestroyed(this.destroyRef)
   ).subscribe(orders => {
     if (this.page === 'orders' && this.customer) this.orders = orders;
     if (this.page === 'checkout' && this.checkoutResult?.order) {
       const current = orders.find(order => order.id === this.checkoutResult?.order?.id);
       if (current) this.checkoutResult = {...this.checkoutResult, order: current};
       else this.checkoutResult = null;
     }
   });
   interval(15_000).pipe(
     filter(() => this.artworkList && !this.busy && !document.hidden && !this.gallerySelectionPending),
     exhaustMap(() => this.loadArtworkBookings().pipe(catchError(() => EMPTY))),
     takeUntilDestroyed(this.destroyRef)
   ).subscribe(bookings => this.applyArtworkBookings(bookings));
   const restoredToken = sessionStorage.getItem('vag-token');
   if (!token && restoredToken) {
     this.restoringSession = true;
     this.http.get('/api/me').pipe(takeUntilDestroyed(this.destroyRef), finalize(() => this.restoringSession = false)).subscribe({
       next: user => {
         if (sessionStorage.getItem('vag-token') !== restoredToken) return;
          this.setSessionUser(user);
         if (this.admin && this.selected?.artistId != null && this.selected.artworkId == null) {
           this.select(this.selected);
         }
         this.openProtectedRoute(this.currentPage);
       },
       error: () => { if (sessionStorage.getItem('vag-token') === restoredToken) this.expireSession(); }
     });
   }
 }

 get admin(): boolean { return this.hasRole('ADMIN'); }

 get techniques(): string[] {
   return [...new Set<string>(this.items.flatMap(item => item.responseTechniqueDto?.name ? [item.responseTechniqueDto.name] : []))]
     .sort((left,right) => left.localeCompare(right,'de'));
 }

 get artworkSizes(): string[] {
   return [...new Set<string>(this.items.flatMap(item => item.size ? [item.size] : []))]
     .sort((left,right) => left.localeCompare(right,'de'));
 }

 get filtered() {
   const artworkPage = this.artworkList;
   const query = this.search.trim().toLocaleLowerCase('de');
   const result = this.items.filter(item => {
      if (this.page === 'favorites' && !(this.customer
        ? this.customerInteractions.stateFor(item.artworkId).favorite
        : this.artworkFavorites.isFavorite(item.artworkId))) return false;
     if (artworkPage && this.availability && !artworkIsBookable(item, this.availability)) return false;
     if (artworkPage && this.technique && item.responseTechniqueDto?.name !== this.technique) return false;
     if (artworkPage && this.sizeFilter && item.size !== this.sizeFilter) return false;
     if (artworkPage && this.maxPrice !== null && this.galleryPrice(item) > this.maxPrice) return false;
     const searchText = [item.title,item.firstname,item.lastname,item.description,item.bio,item.responseTechniqueDto?.name]
       .filter(Boolean).join(' ').toLocaleLowerCase('de');
     return searchText.includes(query);
   });
   if (!artworkPage) return result;
   if (this.gallerySort === 'price-asc') return result.sort((first,second) => this.galleryPrice(first)-this.galleryPrice(second));
   if (this.gallerySort === 'price-desc') return result.sort((first,second) => this.galleryPrice(second)-this.galleryPrice(first));
   if (this.gallerySort === 'title') return result.sort((first,second) => first.title.localeCompare(second.title,'de'));
   if (this.gallerySort === 'rating-asc' || this.gallerySort === 'rating-desc') {
     const direction = this.gallerySort === 'rating-asc' ? 1 : -1;
     return result.sort((first, second) => {
       const firstRating = this.galleryRating(first.artworkId);
       const secondRating = this.galleryRating(second.artworkId);
       const newerFirst = second.artworkId - first.artworkId;
       return direction * (firstRating - secondRating) || newerFirst;
     });
   }
   return result;
 }

  private galleryRating(artworkId: number): number {
    return (this.customer
      ? this.customerInteractions.stateFor(artworkId).stars
      : this.artworkRatings.stateFor(artworkId)().summary.average) ?? 0;
  }

 private galleryPrice(item: {price: number; rentPrice: number}): number {
   return this.availability === 'RENTING' ? item.rentPrice : item.price;
 }

 private clearGalleryFilters(): void {
   this.search = '';
   this.technique = '';
   this.availability = '';
   this.sizeFilter = '';
   this.maxPrice = null;
 }

 load(page: string, artistPosition?: ArtistOverviewPosition): void {
   this.galleryArtist = null;
   this.artistOverviewPosition = null;
   this.page = page;
   this.kind = page === 'favorites' ? 'artworks' : page;
   this.clearGalleryFilters();
   this.fetch('/api/public/' + this.kind, artistPosition);
 }

 fetch(url: string, artistPosition?: ArtistOverviewPosition): void {
   this.listRequest?.unsubscribe();
   this.error = '';
   this.items = [];
   this.busy = true;
   if (this.staff && this.artworkList) this.loadArtworkStatistics();
   const ratingRevision = this.artworkRatings.revision;
   this.listRequest = this.http.get<any[]>(url).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
     next: items => {
       if (this.artworkList) this.artworkRatings.loadCatalog(items, ratingRevision);
       this.items = items;
       this.busy = false;
       if (artistPosition) this.restoreArtistOverviewPosition(artistPosition);
     },
     error: () => { this.busy = false; this.error = 'Die Daten konnten nicht geladen werden.'; },
   });
 }

 protected loadArtworkStatistics(): void {
   this.clearArtworkStatistics();
   this.artworkStatisticsState = 'loading';
   this.artworkStatisticsRequest = this.http.get<ArtworkStatistics[]>('/api/staff/artwork-statistics')
     .pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
       next: statistics => {
         this.artworkStatistics = new Map(statistics.map(artwork => [artwork.artworkId, artwork]));
         this.artworkStatisticsState = 'ready';
       },
       error: () => { this.artworkStatisticsState = 'error'; }
     });
 }

 private clearArtworkStatistics(): void {
   this.artworkStatisticsRequest?.unsubscribe();
   this.artworkStatistics.clear();
   this.artworkStatisticsState = 'idle';
 }

 artistWorks(artist: GalleryArtist): void {
   if (this.page === 'artists') {
     this.artistOverviewPosition = {
       artistId: artist.artistId,
       viewportTop: this.artistCard(artist.artistId)?.getBoundingClientRect().top
     };
   } else if (this.artistOverviewPosition?.artistId !== artist.artistId) {
     this.artistOverviewPosition = null;
   }
   this.galleryArtist = artist;
   this.page = 'artworks';
   this.kind = 'artworks';
   this.clearGalleryFilters();
   this.fetch('/api/public/artworks?artistId=' + artist.artistId);
 }

 returnToArtistOverview(artistId: number): void {
   const alreadyInOverview = this.page === 'artists';
   const position: ArtistOverviewPosition = alreadyInOverview
     ? {artistId, viewportTop: this.artistCard(artistId)?.getBoundingClientRect().top}
     : this.artistOverviewPosition?.artistId === artistId ? this.artistOverviewPosition : {artistId};
   this.closeDetails();
   if (alreadyInOverview) this.restoreArtistOverviewPosition(position);
   else this.load('artists', position);
 }

 private artistCard(artistId: number): HTMLElement | null {
   return document.querySelector<HTMLElement>(`.artist-grid > article[data-artist-id="${artistId}"]`);
 }

 private restoreArtistOverviewPosition(position: ArtistOverviewPosition): void {
   if (this.page !== 'artists') return;
   this.restoreOverviewCardPosition(() => this.artistCard(position.artistId), position.viewportTop);
 }

 returnToArtworkOverview(artworkId: number): void {
   const position = this.artworkOverviewPosition?.artworkId === artworkId ? this.artworkOverviewPosition : null;
   this.closeDetails();
   if (!this.artworkList) {
     this.load('artworks');
     return;
   }
   this.restoreOverviewCardPosition(() => this.artworkCard(artworkId), position?.viewportTop, position?.scrollTop ?? window.scrollY);
 }

 private artworkCard(artworkId: number): HTMLElement | null {
   return document.querySelector<HTMLElement>(`.artwork-card[data-artwork-id="${artworkId}"]`);
 }

 private restoreOverviewCardPosition(findCard: () => HTMLElement | null, savedTop?: number, fallbackScrollTop = 0): void {
   const catalog = this.items;
   const page = this.page;
   afterNextRender(() => {
     if (this.page !== page || this.selected || this.items !== catalog) return;
     const card = findCard();
     if (!card) {
       window.scrollTo({top: fallbackScrollTop, behavior: 'auto'});
       return;
     }
     const bounds = card.getBoundingClientRect();
     const navigationHeight = document.querySelector<HTMLElement>('header.reveal-navigation')?.offsetHeight ?? 0;
     const defaultTop = Math.min(navigationHeight + 12, window.innerHeight / 3);
     const viewportTop = savedTop !== undefined && savedTop < window.innerHeight - 32 && savedTop + bounds.height > 32
       ? savedTop : defaultTop;
     window.scrollTo({top: window.scrollY + bounds.top - viewportTop, behavior: 'auto'});
     card.focus({preventScroll: true});
   }, {injector: this.injector});
 }

 protected readonly picture = galleryImageSource;
 protected readonly useImageFallback = useGalleryImageFallback;

 login(): void {
   this.loginRequest?.unsubscribe();
   this.busy = true;
   this.error = '';
   this.loginRequest = this.http.post<any>('/api/public/login', {username: this.username, password: this.password})
     .pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
       next: user => {
         sessionStorage.setItem('vag-token', user.token);
          this.setSessionUser(user);
         this.password = '';
         this.busy = false;
         if (this.staff) this.page = 'dashboard';
         else if (this.customer && this.guestSelection.length) this.openCheckout();
         else {
           this.message = 'Angemeldet als ' + user.username;
           this.load('artworks');
         }
       },
       error: response => {
         this.busy = false;
         if (response.status === 429) {
           const seconds = Number(response.headers.get('Retry-After'));
           this.error = seconds > 0
             ? `Zu viele Anmeldeversuche. Bitte warte ${seconds} ${seconds === 1 ? 'Sekunde' : 'Sekunden'}.`
             : 'Zu viele Anmeldeversuche. Bitte versuche es später erneut.';
           return;
         }
         this.error = 'Anmeldung fehlgeschlagen.';
       }
     });
 }
 logout(destination: 'home' | 'artworks' = 'artworks'): void {
   if (sessionStorage.getItem('vag-token')) {
     this.http.post('/api/logout', {}).subscribe({error: () => {}});
   }
   this.endSession(destination === 'artworks');
   if (destination === 'home') this.page = 'home';
 }
 openRegister(): void {
   this.message = '';
   if (this.accessPolicyLoaded && !this.registrationAllowed) {
     this.page = 'login';
     if (this.applyingRoute) void this.router.navigate(['login'], {replaceUrl: true});
     this.message = 'Eine Registrierung ist derzeit nicht möglich. In der Demo sind höchstens 10 Konten erlaubt.';
     return;
   }
   this.page = 'register';
 }

 registerCustomer(registration: CustomerRegistration): void {
   if (this.busy || !this.registrationAllowed) return;
   this.error = '';
   this.busy = true;
   this.http.post('/api/public/register', registration)
     .pipe(takeUntilDestroyed(this.destroyRef), finalize(() => this.busy = false))
     .subscribe({
       next: () => {
         if (this.page !== 'register') return;
         this.page = 'login';
         this.message = 'Registrierung gespeichert. Bestätige dein Konto über den Link in der E-Mail.';
         this.refreshAccessPolicy();
       },
       error: response => {
         if (this.page === 'register') this.error = response.status === 409
           ? 'Konto bereits vorhanden oder das Demo-Limit von 10 Konten ist erreicht.'
           : 'Registrierung fehlgeschlagen. Bitte prüfen Sie Ihre Angaben.';
         if (response.status === 409) this.refreshAccessPolicy();
       }
     });
 }
 personalFields(): Field[] {
   return [
     {key:'firstname', label:'Vorname', required:true},
     {key:'lastname', label:'Nachname', required:true},
     {key:'birthdate', label:'Geburtsdatum', type:'date', required:true},
     {key:'phoneNumber', label:'Telefon'}
   ];
 }
 edit(item?:any, detailsLoaded=false){
 if (item && this.artworkList && this.admin && !detailsLoaded) {
   const galleryItems = this.items;
   this.http.get<Record<string, unknown>>('/api/admin/artworks/' + item.artworkId + '/details')
     .pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
       next: details => {
         if (this.artworkList && this.items === galleryItems && this.admin) {
           this.edit({...item, artworkDetails: details}, true);
         }
       },
       error: () => {
         if (this.artworkList && this.items === galleryItems) this.error = 'Werkdaten konnten nicht geladen werden.';
       }
     });
   return;
 }
 if(item && this.page==='artists' && !detailsLoaded){
   this.http.get('/api/admin/artists/'+item.artistId).subscribe({
     next: details => this.edit(details,true),
     error: () => this.error='Künstlerdetails konnten nicht geladen werden.'
   });
   return;
 }
 this.kind=this.page;this.page='edit';this.draft=item?{...item}:{availabilityStatus:'BOTH',artistId:null};this.editId=item?(item.artworkId||item.artistId):null;this.file=null;this.error='';
 this.artworkImageChanges = {files: [], removedImageIds: [], galleryThumbnail: null};
 if (this.kind === 'artists') {
   this.draft = {...this.draft, ...item?.profile, contactPublic: item?.profile?.contactPublic ?? false};
   this.fields = artistFields;
   return;
 }
 if(item?.responseTechniqueDto){this.draft.techniqueName=item.responseTechniqueDto.name;this.draft.materialNames=item.responseTechniqueDto.responseMaterialDtos?.map((m:any)=>m.name).join(', ');}
 this.fields = this.admin ? adminArtworkFields : staffArtworkFields;
 const dimensions = parseArtworkSize(item?.size);
 this.draft.size = dimensions ? formatArtworkSize(dimensions) : null;
 if (this.admin) {
   for (const field of adminArtworkFields) {
     if (field.key.startsWith('details.')) {
       this.draft[field.key] = item?.artworkDetails?.[field.key.slice('details.'.length)] ?? null;
     } else if (field.type === 'currency' && this.draft[field.key] != null) {
       this.draft[field.key] = artworkPriceFormat.format(this.draft[field.key]);
     }
   }
 }
 this.http.get<any[]>('/api/public/artists').pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
   next: artists => this.artists = artists,
   error: () => this.error = 'Künstler konnten nicht geladen werden.'
 });
 }
 selectFile(event:Event){this.file=(event.target as HTMLInputElement).files?.[0]||null;if(this.file&&this.file.size>5*1024*1024){this.error='Das Bild darf maximal 5 MB groß sein.';this.file=null;}}
 openProfile(account?: AccountRow): void {
   const origin = this.page;
   const currentUser = this.user;
   this.error = '';
   this.message = '';
   this.accountProfileRequest?.unsubscribe();
   this.profileOverviewData = null;
   this.profileEditing = false;
   if (!account) {
     this.accountId = null;
     this.draft = {};
     this.fields = [];
   }
   const url = account ? `/api/admin/accounts/${account.id}` : '/api/profile';
   this.accountProfileRequest = this.http.get<AccountProfile>(url)
     .pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
       next: profile => {
         if (this.page !== origin || this.user !== currentUser) return;
         const customerProfile = account ? account.roles.includes('CUSTOMER') : this.customer || 'birthdate' in profile;
         const personalProfile = customerProfile || (account ? account.roles.includes('EMPLOYEE') : this.employee || 'firstname' in profile);
         this.accountId = account?.id ?? null;
         this.draft = {...profile};
         this.page = 'profile';
         this.fields = [{key:'email', label:'E-Mail', type:'email', required:true, maxLength:256}];
         if (account) this.fields.unshift({key:'username', label:'Benutzername', required:true, maxLength:256});
         if (personalProfile) {
           this.fields.push(...this.personalFields().filter(field => customerProfile || field.key !== 'birthdate'));
         }
         if (customerProfile) this.fields.push({key:'street', label:'Straße'}, {key:'houseNumber', label:'Hausnummer'},
           {key:'zipCode', label:'Postleitzahl', type:'number'}, {key:'city', label:'Ort'}, {key:'country', label:'Land'});
         if (this.ownProfileOverview) this.profileOverviewData = profile;
       },
       error: () => {
         if (this.page === origin && this.user === currentUser) this.error = 'Profil konnte nicht geladen werden.';
       }
     });
 }

 get profileOverviewRole(): 'Customer' | 'Employee' | 'Admin' | null {
   if (this.navigationRole === 'customer') return 'Customer';
   if (this.navigationRole === 'employee') return 'Employee';
   if (this.navigationRole === 'admin') return 'Admin';
   return null;
 }

 get ownProfileOverview(): boolean {
   return this.page === 'profile' && this.profileOverviewRole !== null && this.accountId === null;
 }

 startProfileEdit(): void {
   if (!this.ownProfileOverview || !this.profileOverviewData || this.profileSaving) return;
   this.draft = {...this.profileOverviewData};
   this.profileEditing = true;
   this.error = '';
   this.message = '';
   requestAnimationFrame(() => {
     if (this.ownProfileOverview && this.profileEditing) {
       document.querySelector<HTMLInputElement>('.profile-editor input')?.focus();
     }
   });
 }

 private finishProfileEdit(profile: AccountProfile): void {
   this.profileOverviewData = profile;
   this.draft = {...profile};
   this.profileEditing = false;
   requestAnimationFrame(() => {
     if (this.ownProfileOverview && !this.profileEditing) {
       document.querySelector<HTMLButtonElement>('.profile-edit-action')?.focus();
     }
   });
 }

 sendGeneratedPassword(account: AccountRow): void {
   if (!this.admin || this.passwordDeliveryPending || !account.unlocked || account.activationPending) return;
   const currentUser = this.user;
   const ownAccount = account.username === currentUser.username;
   const prompt = `Ein neues Kennwort für ${account.username} erstellen und per E-Mail senden? ` +
     (ownAccount ? 'Du wirst danach abgemeldet.' : 'Bisherige Sitzungen dieses Kontos werden beendet.');
   if (!confirm(prompt)) return;
   this.error = '';
   this.message = '';
   this.passwordDeliveryPending = true;
   this.http.post(`/api/admin/accounts/${account.id}/generated-password`, {})
     .pipe(takeUntilDestroyed(this.destroyRef), finalize(() => this.passwordDeliveryPending = false))
     .subscribe({
       next: () => {
         if (this.user !== currentUser) return;
         if (ownAccount) {
           this.endSession(false);
           this.page = 'login';
           this.message = 'Das neue Kennwort wurde per E-Mail gesendet. Bitte melde dich erneut an.';
         } else {
           this.message = 'Das neue Kennwort wurde an die gespeicherte E-Mail-Adresse gesendet.';
         }
       },
       error: response => {
         if (this.user !== currentUser) return;
         this.error = response.status === 409
           ? 'Das Konto muss aktiv sein und eine gültige E-Mail-Adresse haben.'
           : 'Das neue Kennwort konnte nicht gesendet werden.';
       }
     });
 }

 get editingAccount(): boolean {
   return this.page === 'profile' && this.accountId !== null;
 }

 accountFieldIsMissing(key: string): boolean {
   const value = this.draft[key];
   return value == null || (typeof value === 'string' && value.trim().length === 0);
 }

 get hasMissingAccountFields(): boolean {
   return this.fields.some(field => this.accountFieldIsMissing(field.key));
 }

 private saveProfile(): void {
   if (this.profileSaving || (this.editingAccount && this.hasMissingAccountFields)
       || (this.ownProfileOverview && !this.profileEditing)) return;
   const id = this.accountId;
   const currentUser = this.user;
   const draft = this.draft;
   const url = id === null ? '/api/profile' : `/api/admin/accounts/${id}`;
   this.profileSaving = true;
   this.message = '';
   this.http.put<AccountProfile>(url, draft, {observe: 'response'})
     .pipe(takeUntilDestroyed(this.destroyRef), finalize(() => this.profileSaving = false))
     .subscribe({
       next: response => {
         if (this.user !== currentUser) return;
         const token = response.headers.get('X-VAG-Session-Token');
         if (token && response.body?.username) {
           sessionStorage.setItem('vag-token', token);
           this.user.username = response.body.username;
           this.recordActivity();
         }
         if (this.page !== 'profile') return;
         if (this.draft !== draft) {
           if (id === null && this.ownProfileOverview) this.openProfile();
           return;
         }
         if (id !== null) this.loadAccounts();
         else if (this.ownProfileOverview) {
           if (response.body) this.finishProfileEdit(response.body);
           else this.openProfile();
         }
         this.message = 'Änderungen gespeichert.';
       },
       error: response => {
         if (this.user !== currentUser || this.page !== 'profile' || this.draft !== draft) return;
         this.error = response.status === 409 ? 'Prüfe, ob Benutzername oder E-Mail bereits vergeben sind oder die Kontoaktivierung aussteht.'
           : 'Änderung fehlgeschlagen. Bitte prüfe deine Angaben.';
       }
     });
 }

 cancelEditor(): void {
   if (this.page === 'profile' && this.accountId !== null) {
     this.loadAccounts();
   } else if (this.ownProfileOverview && this.profileOverviewData) {
     this.finishProfileEdit(this.profileOverviewData);
     this.error = '';
     this.message = '';
   } else if (this.page === 'password' && this.profileOverviewRole !== null) {
     this.confirmation = '';
     this.page = 'profile';
     this.openProfile();
   } else {
     this.load(this.kind);
   }
 }

 openPassword(){this.confirmation='';this.page='password';this.message='';this.draft={};this.fields=[{key:'oldPassword',label:'Bisheriges Passwort',type:'password',required:true},{key:'newPassword',label:'Neues Passwort (mindestens 8 Zeichen)',type:'password',required:true}];}
 loadAccounts(): void {
   this.accountProfileRequest?.unsubscribe();
   this.accountId = null;
   this.draft = {};
   this.fields = [];
   this.page = 'accounts';
   this.fetch('/api/admin/accounts');
   this.refreshAccessPolicy();
 }
 lock(account:any){this.http.post('/api/admin/accounts/'+account.id+'/lock',{}).subscribe({next:()=>this.loadAccounts(),error:()=>this.error='Kontostatus konnte nicht geändert werden.'});}
 loadNewsletters(){this.page='newsletters';this.fetch('/api/admin/newsletters');}
 newNewsletter(){this.newsletterPreview=false;this.attachments=[];this.page='newsletter';this.draft={};this.fields=[{key:'titel',label:'Betreff',required:true},{key:'description',label:'Nachricht',required:true}];}
 sendNewsletter(id:number){if(!confirm('Diesen Newsletter jetzt an alle Abonnenten senden?'))return;this.http.post('/api/admin/newsletters/'+id+'/send',{}).subscribe({next:()=>this.message='Newsletter versendet.',error:()=>this.error='Versand fehlgeschlagen.'});}
 subscribe(){this.http.post('/api/public/subscribe',{subscriberEmail:this.subscriptionEmail}).subscribe({next:()=>{this.message='Newsletter abonniert.';this.subscriptionEmail='';},error:()=>this.error='Anmeldung zum Newsletter fehlgeschlagen.'});}
 createAccount(role: string): void {
   if (this.accessPolicyLoaded && !this.registrationAllowed) return;
   if (role === 'CUSTOMER') {
     this.newRole = role;
     this.error = '';
     this.message = '';
     this.page = 'account-create';
     return;
   }
   this.draft = {};
   this.page = 'account-create';
   this.newRole = role;
   this.fields = [
     {key:'username', label:'Benutzername', required:true},
     {key:'email', label:'E-Mail', type:'email', required:true}
   ];
   if (role === 'EMPLOYEE') this.fields.push(...this.personalFields().filter(field => field.key !== 'birthdate'));
 }

 customerCreationPending = false;

 saveCustomerAccount(customer: AdminCustomerCreation): void {
   if (!this.admin || this.customerCreationPending) return;
   const currentUser = this.user;
   const stillEditing = () => this.user === currentUser && this.page === 'account-create' && this.newRole === 'CUSTOMER';
   this.error = '';
   this.customerCreationPending = true;
   this.http.post('/api/admin/accounts?role=CUSTOMER', customer)
     .pipe(takeUntilDestroyed(this.destroyRef), finalize(() => this.customerCreationPending = false))
     .subscribe({
       next: () => {
         if (!stillEditing()) return;
         this.message = 'Konto erstellt. Zugangsdaten wurden per E-Mail gesendet.';
         this.loadAccounts();
       },
       error: response => {
         if (stillEditing()) this.error = response.status === 409 ? 'Das Demo-Limit von 10 Konten ist erreicht.' : 'Konto konnte nicht erstellt werden.';
         if (response.status === 409) this.refreshAccessPolicy();
       }
     });
 }

 deleteAccount(account: AccountRow): void {
   const note = account.roles.includes('CUSTOMER') ? ' Konten mit Bestellungen bleiben erhalten.' : '';
   if (!confirm('Konto „' + account.username + '“ endgültig löschen?' + note)) return;
   this.http.delete('/api/admin/accounts/' + account.id).subscribe({
     next: () => this.loadAccounts(),
     error: response => this.error = response.status === 409
       ? 'Dieses Konto hat Bestellungen und kann nicht gelöscht werden.' : 'Konto konnte nicht gelöscht werden.',
   });
 }
 openContact(){this.page='contact';this.draft={};this.attachments=[];this.fields=[{key:'email',label:'E-Mail',type:'email',required:true},{key:'message',label:'Nachricht (maximal 800 Zeichen)',required:true}];}
 contactFiles(e:Event){this.attachments=Array.from((e.target as HTMLInputElement).files||[]);}
 openPasswordHelp(view: 'password-help' | 'registration-confirmation' = 'password-help'){this.page=view;this.draft={};this.fields=[{key:'email',label:'Registrierte E-Mail-Adresse',type:'email',required:true}];}
 save(){this.error='';if(this.page==='reset'){this.completePasswordReset();return;}if(this.page==='password-help'||this.page==='registration-confirmation'){this.http.post('/api/public/'+this.page,this.draft).subscribe({next:()=>{this.message='Falls ein Konto existiert, wurde eine E-Mail mit den Hinweisen gesendet.';this.page='login';},error:()=>this.error='E-Mail konnte nicht angefordert werden.'});return;}if(this.page==='contact'){if(this.attachments.length>5||this.attachments.some(f=>f.size>5*1024*1024)||String(this.draft.message).length>800){this.error='Bitte Größen- und Zeichenbegrenzung einhalten.';return;}const data=new FormData();data.append('email',this.draft.email);data.append('message',this.draft.message);this.attachments.forEach(f=>data.append('images',f));this.http.post('/api/public/contact',data).subscribe({next:()=>{this.draft={};this.attachments=[];this.message='Nachricht gesendet.';},error:()=>this.error='Nachricht konnte nicht gesendet werden.'});return;}if(this.page==='account-create'){this.http.post('/api/admin/accounts?role='+this.newRole,this.draft).subscribe({next:()=>{this.message=this.newRole==='EMPLOYEE'?'Mitarbeiterkonto angelegt. Bis zur Bestätigung per E-Mail und Passwortvergabe bleibt es gesperrt.':'Konto erstellt. Zugangsdaten wurden per E-Mail gesendet.';this.loadAccounts();},error:response=>{this.error=response.status===409?'Das Demo-Limit von 10 Konten ist erreicht.':'Konto konnte nicht erstellt werden.';if(response.status===409)this.refreshAccessPolicy();}});return;}if(this.page==='newsletter'){const data=new FormData();data.append('titel',this.draft.titel);data.append('description',this.draft.description);this.attachments.forEach((f,i)=>data.append('imageDtoList['+i+'].image',f));this.http.post('/api/admin/newsletters',data).subscribe({next:()=>this.loadNewsletters(),error:()=>this.error='Newsletter konnte nicht gespeichert werden.'});return;}if(this.page==='password'){this.changeOwnPassword();return;}if(this.page==='profile'){this.saveProfile();return;}this.busy=true;
 const data = new FormData();
 for (const field of this.fields) {
   let value = this.draft[field.key];
   if (field.type === 'currency') {
     value = parseArtworkPrice(String(value ?? ''));
     if (value === null) {
       this.busy = false;
       this.error = 'Bitte gib für „' + field.label + '“ einen gültigen Eurobetrag ein.';
       return;
     }
   }
   if (field.key === 'techniqueName' || field.key === 'materialNames') continue;
   if (field.key.startsWith('details.')) value = typeof value === 'string' ? value.trim() : value;
   if (value != null && (value !== '' || !field.key.startsWith('details.'))) {
     data.append(field.profile ? 'profile.' + field.key : field.key, String(value));
   }
 }
 if (this.kind === 'artists' && this.admin) data.append('profile.contactPublic', String(this.draft.contactPublic));
 if (this.kind === 'artworks') {
   // Submit the nullable selection even when every optional field was cleared.
   if (this.admin && !data.has('details.artworkType')) data.append('details.artworkType', '');
   const technique = String(this.draft.techniqueName ?? '').trim();
   const materials = String(this.draft.materialNames ?? '').split(',').map(v => v.trim()).filter(Boolean);
   if (technique || (this.admin && materials.length)) {
     data.append('createTechniqueDto.name', technique);
     materials.forEach((material, i) => data.append('createTechniqueDto.createMaterialDtoList[' + i + '].name', material));
   }
   for (const file of this.artworkImageChanges.files) data.append('additionalImages', file);
   for (const id of this.artworkImageChanges.removedImageIds) data.append('removedImageIds', String(id));
   if (this.artworkImageChanges.galleryThumbnail) {
     data.append('galleryThumbnail', this.artworkImageChanges.galleryThumbnail);
   }
 }
 if(this.file)data.append('createImageDto.image',this.file);
 const url='/api/admin/'+this.kind+(this.editId?'/'+this.editId:'');this.http.request(this.editId?'PUT':'POST',url,{body:data}).subscribe({next:()=>{this.message='Eintrag gespeichert.';this.load(this.kind);},error:()=>{this.busy=false;this.error='Speichern fehlgeschlagen. Bitte prüfen Sie Ihre Angaben und Berechtigungen.';}});}
 remove(item:any){if(!confirm('Diesen Eintrag wirklich löschen?'))return;this.http.delete('/api/admin/'+this.kind+'/'+(item.artworkId||item.artistId)).subscribe({next:()=>this.load(this.page),error:()=>this.error='Löschen nicht möglich. Der Eintrag wird möglicherweise noch verwendet.'});}
}
@Component({selector:'vag-app', imports:[RouterOutlet], template:'<router-outlet />'})
class VAGApplication {}

registerLocaleData(localeDeAt);

bootstrapApplication(VAGApplication, {
  providers: [
    provideZoneChangeDetection(),
    {provide: LOCALE_ID, useValue: 'de-AT'},
    provideHttpClient(withInterceptors([auth])),
    provideRouter([
      {path:'', pathMatch:'full', redirectTo:'artworks'},
      {path:'employee-activation/:token', component:App},
      {path:'reset/:token', component:App},
      {path:'activate/:token', component:App},
      {path:':view', component:App},
      {path:'**', redirectTo:'artworks'}
    ], withHashLocation())
  ]
}).catch(console.error);
