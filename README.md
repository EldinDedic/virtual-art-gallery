# Virtual Art Gallery

**Angular 21 · Java 21 · Spring Boot · PostgreSQL 16 · Flyway · Docker Compose**

VAG ist eine deutschsprachige Galerie für den Kauf und die Miete von Kunstwerken. Gäste können Werke entdecken. Kunden können sie im Raum betrachten und bestellen. Mitarbeiter bearbeiten Übergaben, Administratoren pflegen Katalog und Konten. Der Bestellablauf simuliert Zahlungen. Lokale E-Mails landen in Mailpit.

*English overview* — Explore art, preview framed works at scale, and try the purchase, rental and handover flows. The local sample runs the Angular frontend, the Spring Boot API and PostgreSQL. All sample images are synthetic. Payments are simulated.

## Schnellstart mit leerer Galerie

Voraussetzungen sind Docker Desktop mit Compose v2 und PowerShell. Für die optionalen Prüfskripte wird Node.js 24 benötigt. Im Projektstamm ausführen.

```powershell
.\Init-VAG-Environment.ps1
.\Start-VAG.ps1
```

[Galerie öffnen](http://localhost:2026). Das Initialpasswort für den lokalen Administrator wird erst beim Einrichten auf deinem Gerät erzeugt und liegt in der ignorierten Datei `.env`. Der lokale Benutzername des Administrators ist `admin`. Das Initialisierungsskript überschreibt keine bestehende Datei. Für einen zweiten, unabhängigen Stand eine eigene Datenbank, separate Zugangsdaten und freie Ports verwenden.

## Optionaler Rundgang mit synthetischen Beispielen

Verwende dafür in einem neuen, leeren Projekt beim **ersten Start** die folgenden Befehle anstelle der oben genannten.

```powershell
.\Init-VAG-Environment.ps1 -Sample
.\Start-VAG.ps1
node scripts/smoke-local-sample.mjs
```

Sechs geometrische Landschaften und zwei fiktive Ateliers ermöglichen einen lokalen Rundgang ohne Zugriff auf private Kunstwerke. Die Beispielbilder liegen im Anwendungspaket. Alle Passwörter werden lokal erzeugt.

| Lokale Rolle | Schlüssel in der lokalen Konfiguration | Funktionen |
| --- | --- | --- |
| `customer` | `VAG_DEMO_CUSTOMER_PASSWORD` | Galerie, Raumvorschau, Favoriten und Warenkorb |
| `employee` | `VAG_DEMO_EMPLOYEE_PASSWORD` | Tagesübersicht und Übergaben |
| `admin` | `ADMIN_PASSWORD` | Katalog- und Kontoverwaltung |

Verwende ausschließlich synthetische Inhalte. Eigene Referenzfotos sind für alle Benutzer desselben Kontos sichtbar. Diese lokale Demonstration ist nicht für den Betrieb mit echten Kundendaten oder Zahlungen freigegeben.

## Projektaufbau

| Pfad | Inhalt |
| --- | --- |
| `frontend/` | Angular, Nginx und synthetische Beispielgrafiken |
| `backend/` | REST-API, Spring Security, JPA und Flyway-Migrationen |
| `database/init/` | Einrichtung der lokalen PostgreSQL-Anwendungsrolle |
| `scripts/` | Lokale Prüfungen und Tests mit synthetischen Daten |

## Prüfen und beenden

```powershell
mvn -f backend/pom.xml test
node scripts/check-release.mjs .env
docker compose --profile app stop
```

Die Maven-Tests verwenden eine isolierte H2-Konfiguration. Die optionalen Beispieldaten sind fiktiv. Die Quelltexte enthalten Testwerte und öffentlich bekannte kunsthistorische Werkangaben. Der Test des Beispieldatensatzes setzt PostgreSQL 16 im laufenden Stack voraus. Die lokale Prüfung auf vertrauliche Dateien und bekannte Schlüsselmuster ersetzt keine manuelle Prüfung.

## Grenzen

Das Compose-Projekt heißt `vag-public-local`. Standardports sind 2026 (Web), 28085 (API), 25433 (PostgreSQL), 26026 und 21025 (Mailpit). Bei belegten Ports können vor dem Start die Umgebungsvariablen `VAG_WEB_PORT`, `VAG_API_PORT`, `VAG_DB_PORT`, `VAG_MAIL_WEB_PORT` und `VAG_SMTP_PORT` verwendet werden.

Die lokale Konfiguration bindet Dienste an den eigenen Rechner. [Mailpit](http://localhost:26026) fängt Testmails ab. Datenbank und Mailpit verwenden Docker-Volumes. Eigene Uploads liegen in `backend/data/`. Beides bleibt außerhalb von Git. Vor einem öffentlichen Betrieb sind unter anderem die Speicherung privater Medien, Demo-Berechtigungen, Mailversand, TLS und Backups gesondert einzurichten.

## Aufbau und Datenfluss

```mermaid
flowchart LR
  Browser[Browser] --> Web[Angular und Nginx]
  Web -->|REST| API[Spring Boot und Spring Security]
  API -->|JPA und Flyway| DB[(PostgreSQL)]
  API --> Medien[Lokale Uploads]
  API --> Beispiel[Beispielbilder im JAR]
  API --> Mailpit
```

Die Werkfotos stehen vor der Sofaansicht. Angemeldete Kunden können zuletzt ein Foto ihres eigenen Raums verwenden. Für die Projektion werden Wandmaße und Werkmaße verglichen. Ohne lokale Originalmedien verwendet die Oberfläche vereinfachte Beispielgrafiken.
