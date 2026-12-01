import {Component, ElementRef, input, output, viewChild} from '@angular/core';
import {RouterLink} from '@angular/router';

export type NavigationRole = 'visitor' | 'customer' | 'employee' | 'admin';

const publicLinks = [
  {page: 'home', label: 'Home'},
  {page: 'artworks', label: 'Galerie'},
  {page: 'artists', label: 'Künstler'},
  {page: 'news', label: 'Kunstnews'},
  {page: 'contact', label: 'Kontakt'}
];

const employeeLinks = [
  {page: 'dashboard', label: 'Dashboard'},
  {page: 'artworks', label: 'Kunstwerke'},
  {page: 'artists', label: 'Künstler'},
  {page: 'staff-orders', label: 'Bestellungen'},
  {page: 'staff-news', label: 'Kunstnews'},
  {page: 'newsletters', label: 'Newsletter'}
];

const adminLinks = [...employeeLinks, {page: 'accounts', label: 'Konten'}];

@Component({
  selector: 'vag-main-navigation',
  imports: [RouterLink],
  templateUrl: './main-navigation.component.html',
  styleUrl: './main-navigation.component.css',
  host: {'(document:click)': 'closeAccountOnOutsideClick($event)'}
})
export class MainNavigationComponent {
  readonly role = input.required<NavigationRole>();
  readonly page = input.required<string>();
  readonly cartCount = input.required<number>();
  readonly refreshGallery = output<void>();
  readonly signOut = output<'home' | 'artworks'>();

  private readonly accountMenu = viewChild<ElementRef<HTMLDetailsElement>>('accountMenu');

  protected get staff(): boolean {
    return this.role() === 'admin' || this.role() === 'employee';
  }

  protected get links() {
    if (this.role() === 'admin') return adminLinks;
    return this.staff ? employeeLinks : publicLinks;
  }

  protected get cartRoute(): string {
    if (this.role() === 'customer') return '/checkout';
    return this.cartCount() > 0 ? '/register' : '/login';
  }

  protected activateLink(page: string, event: MouseEvent): void {
    if (page === 'artworks' && this.page() === 'artworks' &&
        event.button === 0 && !event.ctrlKey && !event.metaKey && !event.shiftKey && !event.altKey) {
      this.refreshGallery.emit();
    }
  }

  protected closeAccountOnOutsideClick(event: MouseEvent): void {
    const menu = this.accountMenu()?.nativeElement;
    if (menu?.open && event.target instanceof Node && !menu.contains(event.target)) menu.open = false;
  }

  protected closeAccountOnEscape(event: Event, menu: HTMLDetailsElement, trigger: HTMLElement): void {
    if (!menu.open) return;
    event.stopPropagation();
    menu.open = false;
    trigger.focus();
  }
}
