package at.spengergasse.VAG_Diplomarbeit;

import at.spengergasse.VAG_Diplomarbeit.domain.Artist;
import at.spengergasse.VAG_Diplomarbeit.domain.Artwork;
import at.spengergasse.VAG_Diplomarbeit.domain.AvailabilityStatus;
import at.spengergasse.VAG_Diplomarbeit.domain.ImageEntity;
import at.spengergasse.VAG_Diplomarbeit.domain.authentication.Role;
import at.spengergasse.VAG_Diplomarbeit.repository.ArtistRepository;
import at.spengergasse.VAG_Diplomarbeit.repository.ArtworkRepository;
import at.spengergasse.VAG_Diplomarbeit.repository.ImageRepository;
import at.spengergasse.VAG_Diplomarbeit.service.AddressService;
import at.spengergasse.VAG_Diplomarbeit.service.authentication.CustomerService;
import at.spengergasse.VAG_Diplomarbeit.service.authentication.EmployeeService;
import at.spengergasse.VAG_Diplomarbeit.service.authentication.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

@Component
@Profile("local & !production & !prod")
@ConditionalOnProperty(name = "vag.sample-data", havingValue = "true")
@RequiredArgsConstructor
public class SampleDataInitializer implements CommandLineRunner {
    private final JdbcTemplate database;
    private final ArtistRepository artists;
    private final ArtworkRepository artworks;
    private final ImageRepository images;
    private final UserService users;
    private final CustomerService customers;
    private final EmployeeService employees;
    private final AddressService addresses;

    @Value("${VAG_DEMO_EMPLOYEE_PASSWORD}")
    private String employeePassword;
    @Value("${VAG_DEMO_CUSTOMER_PASSWORD}")
    private String customerPassword;
    @Value("${vag.demo-data:false}")
    private boolean originalCatalog;

    @Override
    @Transactional
    public void run(String... args) {
        if (originalCatalog) throw new IllegalStateException("Nur einen Beispielkatalog aktivieren.");
        database.execute("SELECT pg_advisory_xact_lock(hashtext('vag.original-catalog'))");
        // Den lokalen Beispielbestand ausschließlich beim ersten leeren Start anlegen.
        if (artists.count() != 0 || artworks.count() != 0 || customers.count() != 0 || employees.count() != 0) return;
        if (employeePassword.isBlank() || customerPassword.isBlank() || employeePassword.equals(customerPassword)) {
            throw new IllegalStateException("Separate lokale Demopasswörter über Init-VAG-Environment.ps1 erzeugen.");
        }
        var employee = users.add("employee", employeePassword, "employee@example.invalid", Set.of(Role.EMPLOYEE));
        employees.add(employee, "Alex", "Beispiel", null);
        var customer = users.add("customer", customerPassword, "customer@example.invalid", Set.of(Role.CUSTOMER));
        var address = addresses.add("Musterweg", "1", 1010, "Wien", "Österreich");
        customers.add("Kim", "Beispiel", LocalDate.of(1990, 1, 1), null, address, customer);

        var titles = List.of("Morgenrot", "Am Fluss", "Sandstein", "Abendlicht", "Fernsicht", "Blaue Stunde");
        for (int i = 0; i < 2; i++) {
            Artist artist = new Artist();
            artist.setFirstname("Atelier");
            artist.setLastname(i == 0 ? "Nord" : "Süd");
            artist.setBio("Fiktives Atelier für die lokale VAG-Vorführung.");
            artist.setBirthdate(LocalDate.of(1990, 1, i + 1));
            artist.setImageEntity(sampleImage(i + 7, null));
            artists.save(artist);
            for (int j = 0; j < 3; j++) {
                int index = 3 * i + j;
                Artwork work = new Artwork();
                work.setArtist(artist);
                work.setTitle(titles.get(index));
                work.setDescription("Geometrische Landschaft aus dem lokalen Beispielkatalog.");
                work.setSize("60 × 90 cm");
                work.setPrice(300 + 50 * index);
                work.setRentPrice(10 + index);
                work.setCreationDate("2025-01-01");
                work.setAvailabilityStatus(AvailabilityStatus.BOTH);
                artworks.save(work);
                work.setImageEntity(sampleImage(index + 1, work));
            }
        }
    }

    private ImageEntity sampleImage(int number, Artwork work) {
        ImageEntity image = new ImageEntity();
        image.setImgPath("sample-" + number + ".png");
        image.setArtwork(work);
        return images.save(image);
    }
}
