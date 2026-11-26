package at.spengergasse.VAG_Diplomarbeit.catalog;

import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Objects;

/** Metadata for the numbered files of the restored VAG sample catalog. */
public final class OriginalCatalogV8 {
    private static final String LEGACY_DESCRIPTION = "Kunstwerk aus der Virtual Art Gallery Beispielsammlung.";

    private enum Creator {
        HASSAM(0, "Childe", "Hassam", "1859-10-17",
                "US-amerikanischer Impressionist. Er malte Stadtansichten und Landschaften, darunter die Küste Neuenglands."),
        BELLOWS(3, "George", "Bellows", "1882-08-12",
                "US-amerikanischer Maler und Grafiker. Bei Robert Henri ausgebildet, malte er das städtische Leben in New York."),
        EMILY_SARGENT(4, "Emily", "Sargent", null,
                "1857 in Rom geborene US-amerikanische Aquarellistin. Sie malte Landschaften und Straßenansichten auf ihren Reisen."),
        GAUGUIN(1, "Paul", "Gauguin", "1848-06-07",
                "Französischer Maler. Sein Spätwerk entstand in Polynesien, zuletzt auf den Marquesas-Inseln."),
        HOMER(-1, "Winslow", "Homer", "1836-02-24",
                "US-amerikanischer Maler und Illustrator. Neben Küstenszenen malte er in den Adirondacks Aquarelle von Anglern und Seen."),
        HENRI(-1, "Robert", "Henri", "1865-06-24",
                "US-amerikanischer Maler und Lehrer. Er wurde mit der Ashcan School bekannt und unterrichtete unter anderem George Bellows."),
        MONET(2, "Claude", "Monet", "1840-11-14",
                "Französischer Impressionist. In Werkserien wie seinen Ansichten der Themse untersuchte er wechselndes Licht."),
        MASEK(-1, "Karel Vítězslav", "Mašek", "1865-09-01",
                "Tschechischer Maler, Illustrator und Lehrer. Zu seinem Werk zählen symbolistische Bilder und Naturstudien."),
        JOHN_SARGENT(-1, "John Singer", "Sargent", "1856-01-12",
                "In Florenz geborener US-amerikanischer Maler. Er wurde als Porträtist bekannt und malte auf Reisen auch Landschaften."),
        TUCKER(-1, "Allen", "Tucker", "1866-07-29",
                "US-amerikanischer Maler. Er begann als Architekt und studierte Malerei bei John Henry Twachtman."),
        FORAIN(-1, "Jean-Louis", "Forain", "1852-10-23",
                "Französischer Maler, Zeichner und Grafiker. Er stellte mit den Impressionisten aus."),
        UNKNOWN(-1, "", "Unbekannt", null,
                "Die National Gallery of Art katalogisiert das Werk als französisch, 19. Jahrhundert."),
        PRENDERGAST(-1, "Maurice", "Prendergast", "1858-10-10",
                "In Neufundland geborener US-amerikanischer Postimpressionist. Er malte Stadtansichten und Szenen des öffentlichen Lebens.");

        final int legacyStudio;
        final String firstName;
        final String lastName;
        final LocalDate birthDate;
        final String biography;

        Creator(int legacyStudio, String firstName, String lastName, String birthDate, String biography) {
            this.legacyStudio = legacyStudio;
            this.firstName = firstName;
            this.lastName = lastName;
            this.birthDate = birthDate == null ? null : LocalDate.parse(birthDate);
            this.biography = biography;
        }
    }

    private enum Medium {
        OIL("Öl auf Leinwand", "Ölfarbe", "Leinwand"),
        WATERCOLOUR("Aquarell", "Aquarellfarbe", "Papier"),
        WATERCOLOUR_GRAPHITE("Aquarell über Graphit auf Velinpapier", "Aquarellfarbe", "Graphit", "Velinpapier"),
        RED_GREEN_WATERCOLOUR("Aquarell in Rot und Grün", "Aquarellfarbe"),
        CHALK("Schwarze Kreide auf Velinpapier", "Schwarze Kreide", "Velinpapier"),
        OIL_ON_WOOD("Öl auf Leinwand, auf Holz aufgezogen", "Ölfarbe", "Leinwand", "Holz"),
        HARBOUR_WATERCOLOUR("Aquarell, Graphit und Gouache auf Velinpapier",
                "Aquarellfarbe", "Graphit", "Gouache", "Velinpapier");

        final String label;
        final List<String> materials;

        Medium(String label, String... materials) {
            this.label = label;
            this.materials = List.of(materials);
        }
    }

    private record Work(String legacyTitle, String title, Creator creator, Medium medium,
                        String year, String size, String description) {
        Work(String title, Creator creator, Medium medium, String year, String size, String description) {
            this(title, title, creator, medium, year, size, description);
        }
    }

    // The list order matches image files 0.png through 14.png.
    private static final List<Work> WORKS = List.of(
            new Work("A North East Headland", Creator.HASSAM, Medium.OIL, "1901", "63,8 × 76,4 cm",
                    "Eine felsige Landzunge ragt in das türkisfarbene Wasser."),
            new Work("Blue Morning", Creator.BELLOWS, Medium.OIL, "1909", "86,3 × 111,7 cm",
                    "Arbeiter auf der Baustelle der Pennsylvania Station in New York, gesehen unter einer Hochbahn."),
            new Work("Church and Street", "Church and Street, Camprodon", Creator.EMILY_SARGENT, Medium.WATERCOLOUR,
                    "1902", "33,97 × 31,75 cm", "Eine helle Kirchenfassade an einer Straße im katalanischen Camprodon."),
            new Work("The Invocation", Creator.GAUGUIN, Medium.OIL, "1903", "65,5 × 75,6 cm",
                    "Eine stehende Figur hebt die Arme. Weitere Figuren sitzen in einer farbigen Landschaft."),
            new Work("The Rise", Creator.HOMER, Medium.WATERCOLOUR_GRAPHITE, "1900", "35 × 52,7 cm",
                    "Ein Angler sitzt in einem Kanu auf dunklem Wasser vor einem bewaldeten Ufer."),
            new Work("Snow in New York", Creator.HENRI, Medium.OIL, "1902", "81,3 × 65,5 cm",
                    "Schnee bedeckt eine New Yorker Seitenstraße mit einer Pferdekutsche und hohen Häusern."),
            new Work("The House Of Parliament Sunset", "The Houses of Parliament, Sunset", Creator.MONET, Medium.OIL,
                    "1903", "81,3 × 92,5 cm", "Die Silhouette des Londoner Parlaments spiegelt sich im Abendlicht in der Themse."),
            new Work("Study of the Shrub", Creator.MASEK, Medium.RED_GREEN_WATERCOLOUR, "1900", "30,5 × 17,2 cm",
                    "Pflanzenstudie mit roten und grünen Blättern an einem Zweig."),
            new Work("Simplon Pass", Creator.JOHN_SARGENT, Medium.OIL, "1911", "71,8 × 92,6 cm",
                    "Felsiges Gelände und Wasserläufe vor dem Hübschhorn am Simplonpass."),
            new Work("New York", Creator.BELLOWS, Medium.OIL, "1911", "106,7 × 152,4 cm",
                    "Menschen und Fahrzeuge füllen einen belebten New Yorker Straßenraum zwischen hohen Gebäuden."),
            new Work("Madison Square Snow", "Madison Square, Snow", Creator.TUCKER, Medium.OIL, "1904", "50,8 × 60,9 cm",
                    "Blick aus erhöhter Perspektive auf den verschneiten Madison Square in New York."),
            new Work("Le Poilu - French Soldier Writing Home", "Le Poilu (French Soldier Writing Home)",
                    Creator.FORAIN, Medium.CHALK, "um 1900", "36,2 × 32,2 cm",
                    "Die Kreidezeichnung zeigt einen sitzenden französischen Soldaten beim Schreiben."),
            new Work("Melon and Lemon", Creator.UNKNOWN, Medium.OIL_ON_WOOD, "um 1900", "36,8 × 29,9 cm",
                    "Eine Zitrone und eine aufgeschnittene Melone bilden das Stillleben."),
            new Work("Docks East Boston", "Docks, East Boston", Creator.PRENDERGAST, Medium.HARBOUR_WATERCOLOUR,
                    "1900–1904", "36,8 × 54 cm", "Segelschiffe, Pferdewagen und Menschen beleben die Docks in East Boston."),
            new Work("Cordoba", Creator.EMILY_SARGENT, Medium.WATERCOLOUR, "1904", "35,56 × 25,4 cm",
                    "Ein von hellen Häusern gesäumter Straßenzug in Córdoba unter blauem Himmel.")
    );

    private record LegacyWork(long id, String title, String description, Long techniqueId, Long imageId) {}

    private OriginalCatalogV8() {}

    public static int checksum() {
        var profiles = Arrays.stream(Creator.values()).map(creator ->
                Arrays.asList(creator.legacyStudio, creator.firstName, creator.lastName, creator.birthDate, creator.biography).toString())
                .toList();
        var techniques = Arrays.stream(Medium.values()).map(medium -> medium.label + medium.materials).toList();
        return Objects.hash(WORKS.toString(), profiles, techniques, LEGACY_DESCRIPTION);
    }

    public static boolean enrich(JdbcTemplate database) {
        database.execute("SELECT pg_advisory_xact_lock(hashtext('vag.original-catalog'))");
        var profiles = new ArrayList<Long>();
        var artworkIds = new ArrayList<Long>();

        // Check the whole reference catalog before writing any rows.
        for (int studio = 0; studio < 5; studio++) {
            var ids = database.queryForList("""
                    SELECT artistid FROM artist
                    WHERE firstname = ? AND lastname = ? AND bio = 'Very exciting life'
                      AND phonenumber IS NULL AND address IS NULL
                    """, Long.class, "Max " + studio, "Mustermann " + studio);
            if (ids.size() != 1) return false;
            long artistId = ids.getFirst();
            profiles.add(artistId);
            var entries = database.query("""
                    SELECT id, title, description, technique_id, image_id FROM artwork WHERE artist_id = ?
                    """, (row, index) -> new LegacyWork(row.getLong("id"), row.getString("title"),
                    row.getString("description"), row.getObject("technique_id", Long.class),
                    row.getObject("image_id", Long.class)), artistId);
            if (entries.size() != 3) return false;
            for (Work work : WORKS.subList(studio * 3, studio * 3 + 3)) {
                var matches = entries.stream()
                        .filter(row -> work.legacyTitle.equals(row.title) && LEGACY_DESCRIPTION.equals(row.description)
                                && row.techniqueId == null && row.imageId != null)
                        .toList();
                if (matches.size() != 1) return false;
                artworkIds.add(matches.getFirst().id);
            }
        }

        var artistIds = new EnumMap<Creator, Long>(Creator.class);
        for (Creator creator : Creator.values()) {
            if (creator.legacyStudio >= 0) {
                long id = profiles.get(creator.legacyStudio);
                database.update("""
                        UPDATE artist SET firstname = ?, lastname = ?, birthdate = ?, bio = ?, image_id = NULL
                        WHERE artistid = ?
                        """, creator.firstName, creator.lastName, creator.birthDate, creator.biography, id);
                artistIds.put(creator, id);
            } else {
                artistIds.put(creator, database.queryForObject("""
                        INSERT INTO artist (firstname, lastname, birthdate, bio) VALUES (?, ?, ?, ?)
                        RETURNING artistid
                        """, Long.class, creator.firstName, creator.lastName, creator.birthDate, creator.biography));
            }
        }

        var techniqueIds = new EnumMap<Medium, Long>(Medium.class);
        for (Medium medium : Medium.values()) {
            long id = database.queryForObject("INSERT INTO technique (name) VALUES (?) RETURNING techniqueid",
                    Long.class, medium.label);
            for (String material : medium.materials) {
                database.update("INSERT INTO material (techniqueid, name) VALUES (?, ?)", id, material);
            }
            techniqueIds.put(medium, id);
        }

        for (int index = 0; index < WORKS.size(); index++) {
            Work work = WORKS.get(index);
            database.update("""
                    UPDATE artwork SET title = ?, description = ?, artist_id = ?, technique_id = ?,
                        creationdate = ?, size = ? WHERE id = ?
                    """, work.title, work.description, artistIds.get(work.creator), techniqueIds.get(work.medium),
                    work.year, work.size, artworkIds.get(index));
        }
        return true;
    }
}
