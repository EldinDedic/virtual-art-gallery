package at.spengergasse.VAG_Diplomarbeit.service.mails;

import at.spengergasse.VAG_Diplomarbeit.domain.authentication.Customer;
import at.spengergasse.VAG_Diplomarbeit.domain.authentication.Employee;
import at.spengergasse.VAG_Diplomarbeit.domain.authentication.User;
import at.spengergasse.VAG_Diplomarbeit.dto.authentication.AdminDtos;
import at.spengergasse.VAG_Diplomarbeit.dto.authentication.CustomerDtos;
import at.spengergasse.VAG_Diplomarbeit.dto.authentication.EmployeeDtos;
import at.spengergasse.VAG_Diplomarbeit.security.InputValidation;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.io.File;
import java.util.List;

@Async
@Service
@RequiredArgsConstructor
public class MailService {

    private final JavaMailSender mailSender;


    @Value("${vag.news.email}")
    public String useEmail;

    public void sendSimpleMail(String to, String subject, String content, List<String> imagePaths) throws MessagingException {

        String formattedContent = formatContent(content);
        MimeMessage mimeMessage = mailSender.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, true, "UTF-8");


        helper.setFrom(useEmail);
        helper.setTo(to);
        helper.setSubject(subject);
        helper.setText(formattedContent, true);

        if (imagePaths != null && !imagePaths.isEmpty()) {
            for (String imagePath : imagePaths) {
                File file = new File(imagePath);
                if (file.exists() && file.isFile()) {
                    FileSystemResource fileResource = new FileSystemResource(file);
                    helper.addAttachment(file.getName(), fileResource);
                } else {
                    System.out.println("Datei existiert nicht oder ist kein gültiges Bild: " + imagePath);
                }
            }
        }


        mailSender.send(mimeMessage);


        /*SimpleMailMessage message = new SimpleMailMessage();
        MimeMessage mimeMessage = mailSender.createMimeMessage();
        mimeMessage.addHeader("X-Priority", "1");
        MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, true, "UTF-8");

        helper.setFrom(useEmail);
        helper.setReplyTo(useEmail);
        message.setTo(to);
        message.setSubject(subject);
        message.setText(content);

        if (imagePath!=null) {
            FileSystemResource file = new FileSystemResource(new File(imagePath));

            message.setText(content +file);
        }
        mailSender.send(message);*/
}

    private String formatContent(String content) {
        StringBuilder formattedContent = new StringBuilder();
        formattedContent.append("Sehr geehrte KundInnen,<br><br>"); // Begrüßung
        formattedContent.append(content); // Dynamischer Inhalt
        formattedContent.append("<br><br>Mit freundlichen Grüßen,<br>Mo<br>Ihr VAG-Team"); // Abschiedsgruß
        return formattedContent.toString();
    }

    // --- Register and Account Management Emails vvv

    public void sendRegistrationConfirmationMail(User user, Customer customer) throws MessagingException {

        String firstname = customer.getFirstname();
        String lastname = customer.getLastname();
        String username = user.getUsername();
        String email = user.getEmail();
        String registrationNumber = user.getRegistrationNumber();

        if (InputValidation.isEmailValid(email)) {
            StringBuilder formattedContent = new StringBuilder();
            formattedContent.append("Sehr geehrte/r Kunde/in %s %s,<br><br>".formatted(firstname, lastname));
            formattedContent.append("Sie haben jetzt ein Konto auf Virtual Art Gallery.<br>");
            formattedContent.append("Bitte loggen Sie sich ein.<br><br>");
            formattedContent.append("<a href=\"http://localhost:18086/#login\" target=\"_blank\" style=\"display: inline-block; padding: 10px 20px; background-color: #b2899f; color: white; text-decoration: none; border-radius: 5px; font-weight: bold;\">Zum Einloggen</a><br><br>");
            formattedContent.append("Ihre Registrierungsnummer ist: %s".formatted(registrationNumber));
            formattedContent.append("<br><br>Mit freundlichen Grüßen<br>Ihr VAG-Team");

            MimeMessage mimeMessage = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, true, "UTF-8");

            helper.setFrom(useEmail);
            helper.setTo(email);
            helper.setSubject("Willkommen bei VAG, %s!".formatted(username));
            helper.setText(formattedContent.toString(), true);

            mailSender.send(mimeMessage);
        } else {
            System.err.println("Invalid Email, no E-Mail sent.");
        }
    }

    public void sendNewCustomerConfirmationMailWithPassword(User user, String plainPassword, Customer customer) throws MessagingException {

        String firstname = customer.getFirstname();
        String lastname = customer.getLastname();
        String username = user.getUsername();
        String email = user.getEmail();
        String registrationNumber = user.getRegistrationNumber();

        if (InputValidation.isEmailValid(email)) {
            StringBuilder formattedContent = new StringBuilder();
            formattedContent.append("Sehr geehrte/r Kunde/in %s %s,<br><br>".formatted(firstname, lastname));
            formattedContent.append("Sie haben jetzt ein Konto auf Virtual Art Gallery.<br>");
            formattedContent.append("Ihre Daten lauten: Username - <b>%s</b>   Passwort - <b>%s</b><br><br>".formatted(username, plainPassword));
            formattedContent.append("Bitte loggen Sie sich ein und ändern Sie Ihr Passwort.<br><br>");
            formattedContent.append("<a href=\"http://localhost:18086/#login\" target=\"_blank\" style=\"display: inline-block; padding: 10px 20px; background-color: #b2899f; color: black; text-decoration: none; border-radius: 5px;\">Zum Einloggen</a><br><br>");
            formattedContent.append("Ihr Registrierungsnummer ist: %s".formatted(registrationNumber));
            formattedContent.append("<br><br>Mit freundlichen Grüßen<br>Ihr VAG-Team");

            MimeMessage mimeMessage = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, true, "UTF-8");

            helper.setFrom(useEmail);
            helper.setTo(email);
            helper.setSubject("Willkommen in VAG, %s!".formatted(username));
            helper.setText(formattedContent.toString(), true);

            mailSender.send(mimeMessage);
        } else {
            System.err.println("Invalid Email, no E-Mail sent.");
        }
    }

    public void sendNewEmployeeConfirmationMailWithPassword(User user, String plainPassword, Employee employee) throws MessagingException {

        String firstname = employee.getFirstname();
        String lastname = employee.getLastname();
        String username = user.getUsername();
        String email = user.getEmail();
        String registrationNumber = user.getRegistrationNumber();

        if (InputValidation.isEmailValid(email)) {
            StringBuilder formattedContent = new StringBuilder();
            formattedContent.append("Sehr geehrte/r MitarbeiterIn %s %s,<br><br>".formatted(firstname, lastname));
            formattedContent.append("Es wurde Ihnen ein Mitarbeiterkonto auf Virtual Art Gallery erstellt.<br>");
            formattedContent.append("Ihre Daten lauten: Username - <b>%s</b>   Passwort - <b>%s</b><br><br>".formatted(username, plainPassword));
            formattedContent.append("Bitte loggen Sie sich ein und ändern Sie Ihr Passwort.<br><br>");
            formattedContent.append("<a href=\"http://localhost:18086/#login\" target=\"_blank\" style=\"display: inline-block; padding: 10px 20px; background-color: #b2899f; color: black; text-decoration: none; border-radius: 5px;\">Zum Einloggen</a><br><br>");
            formattedContent.append("Ihr Registrierungsnummer ist: %s".formatted(registrationNumber));
            formattedContent.append("<br><br>Mit freundlichen Grüßen<br>Ihr VAG-Team");

            MimeMessage mimeMessage = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, true, "UTF-8");

            helper.setFrom(useEmail);
            helper.setTo(email);
            helper.setSubject("Sie sind Mitarbeiter bei VAG.");
            helper.setText(formattedContent.toString(), true);

            mailSender.send(mimeMessage);
        } else {
            System.err.println("Invalid Email, no E-Mail sent.");
        }
    }

    public void sendNewAdminConfirmationMailWithPassword(User user, String plainPassword) throws MessagingException {

        String username = user.getUsername();
        String email = user.getEmail();
        String registrationNumber = user.getRegistrationNumber();

        if (InputValidation.isEmailValid(email)) {
            StringBuilder formattedContent = new StringBuilder();
            formattedContent.append("Sehr geehrte/r Admin %s,<br><br>".formatted(username));
            formattedContent.append("Es wurde Ihnen ein Adminkonto auf Virtual Art Gallery erstellt.<br>");
            formattedContent.append("Ihre Daten lauten: Username - <b>%s</b>   Passwort - <b>%s</b><br><br>".formatted(username, plainPassword));
            formattedContent.append("Bitte loggen Sie sich ein und ändern Sie Ihr Passwort.<br><br>");
            formattedContent.append("<a href=\"http://localhost:18086/#login\" target=\"_blank\" style=\"display: inline-block; padding: 10px 20px; background-color: #b2899f; color: black; text-decoration: none; border-radius: 5px;\">Zum Einloggen</a><br><br>");
            formattedContent.append("Ihr Registrierungsnummer ist: %s".formatted(registrationNumber));
            formattedContent.append("<br><br>Mit freundlichen Grüßen<br>Ihr VAG-Team");

            MimeMessage mimeMessage = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, true, "UTF-8");

            helper.setFrom(useEmail);
            helper.setTo(email);
            helper.setSubject("Sie sind Admin bei VAG.");
            helper.setText(formattedContent.toString(), true);

            mailSender.send(mimeMessage);
        } else {
            System.err.println("Invalid Email, no E-Mail sent.");
        }
    }

    public void sendAdminConfirmationChangedEmail(AdminDtos.ProfileDto adminProfileDto) throws MessagingException {

        String username = adminProfileDto.getUsername();
        String email = adminProfileDto.getEmail();
        String registrationNumber = adminProfileDto.getRegistrationNumber();

        if (InputValidation.isEmailValid(email)) {
            StringBuilder formattedContent = new StringBuilder();
            formattedContent.append("Sehr geehrte/r Admin %s,<br><br>".formatted(username));
            formattedContent.append("Sie haben Ihr Email-Adresse geändert.<br>");
            formattedContent.append("<a href=\"http://localhost:18086/#login\" target=\"_blank\" style=\"display: inline-block; padding: 10px 20px; background-color: #b2899f; color: black; text-decoration: none; border-radius: 5px;\">Zum Einloggen</a><br><br>");
            formattedContent.append("Ihr Registrierungsnummer ist: %s".formatted(registrationNumber));
            formattedContent.append("<br><br>Mit freundlichen Grüßen<br>Ihr VAG-Team");

            MimeMessage mimeMessage = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, true, "UTF-8");

            helper.setFrom(useEmail);
            helper.setTo(email);
            helper.setSubject("Ihr Email wurde erfolgreich aktualisiert!");
            helper.setText(formattedContent.toString(), true);

            mailSender.send(mimeMessage);
        } else {
            System.err.println("Invalid Email, no E-Mail sent.");
        }
    }

    public void sendAdminConfirmationChangedPassword(AdminDtos.ProfileDto adminProfileDto) throws MessagingException {

        String username = adminProfileDto.getUsername();
        String email = adminProfileDto.getEmail();
        String registrationNumber = adminProfileDto.getRegistrationNumber();

        if (InputValidation.isEmailValid(email)) {
            StringBuilder formattedContent = new StringBuilder();
            formattedContent.append("Sehr geehrte/r Admin %s,<br><br>".formatted(username));
            formattedContent.append("Sie haben Ihr Passwort geändert.<br>");
            formattedContent.append("<a href=\"http://localhost:18086/#login\" target=\"_blank\" style=\"display: inline-block; padding: 10px 20px; background-color: #b2899f; color: black; text-decoration: none; border-radius: 5px;\">Zum Einloggen</a><br><br>");
            formattedContent.append("Ihr Registrierungsnummer ist: %s".formatted(registrationNumber));
            formattedContent.append("<br><br>Mit freundlichen Grüßen<br>Ihr VAG-Team");

            MimeMessage mimeMessage = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, true, "UTF-8");

            helper.setFrom(useEmail);
            helper.setTo(email);
            helper.setSubject("Ihr Passwort wurde erfolgreich aktualisiert!");
            helper.setText(formattedContent.toString(), true);

            mailSender.send(mimeMessage);
        } else {
            System.err.println("Invalid Email, no E-Mail sent.");
        }
    }

    public void sendEmployeeConfirmationChangedEmail(EmployeeDtos.ProfileDto employeeProfileDto) throws MessagingException {

        String username = employeeProfileDto.getUsername();
        String email = employeeProfileDto.getEmail();
        String registrationNumber = employeeProfileDto.getRegistrationNumber();

        if (InputValidation.isEmailValid(email)) {
            StringBuilder formattedContent = new StringBuilder();
            formattedContent.append("Sehr geehrte/r MitarbeiterIn %s,<br><br>".formatted(username));
            formattedContent.append("Sie haben Ihr Email-Adresse geändert.<br>");
            formattedContent.append("<a href=\"http://localhost:18086/#login\" target=\"_blank\" style=\"display: inline-block; padding: 10px 20px; background-color: #b2899f; color: black; text-decoration: none; border-radius: 5px;\">Zum Einloggen</a><br><br>");
            formattedContent.append("Ihr Registrierungsnummer ist: %s".formatted(registrationNumber));
            formattedContent.append("<br><br>Mit freundlichen Grüßen<br>Ihr VAG-Team");

            MimeMessage mimeMessage = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, true, "UTF-8");

            helper.setFrom(useEmail);
            helper.setTo(email);
            helper.setSubject("Ihr Email wurde erfolgreich aktualisiert!");
            helper.setText(formattedContent.toString(), true);

            mailSender.send(mimeMessage);
        } else {
            System.err.println("Invalid Email, no E-Mail sent.");
        }
    }

    public void sendEmployeeConfirmationChangedPassword(EmployeeDtos.ProfileDto employeeProfileDto) throws MessagingException {

        String username = employeeProfileDto.getUsername();
        String email = employeeProfileDto.getEmail();
        String registrationNumber = employeeProfileDto.getRegistrationNumber();

        if (InputValidation.isEmailValid(email)) {
            StringBuilder formattedContent = new StringBuilder();
            formattedContent.append("Sehr geehrte/r MitarbeiterIn %s,<br><br>".formatted(username));
            formattedContent.append("Sie haben Ihr Passwort geändert.<br>");
            formattedContent.append("<a href=\"http://localhost:18086/#login\" target=\"_blank\" style=\"display: inline-block; padding: 10px 20px; background-color: #b2899f; color: black; text-decoration: none; border-radius: 5px;\">Zum Einloggen</a><br><br>");
            formattedContent.append("Ihr Registrierungsnummer ist: %s".formatted(registrationNumber));
            formattedContent.append("<br><br>Mit freundlichen Grüßen<br>Ihr VAG-Team");

            MimeMessage mimeMessage = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, true, "UTF-8");

            helper.setFrom(useEmail);
            helper.setTo(email);
            helper.setSubject("Ihr Passwort wurde erfolgreich aktualisiert!");
            helper.setText(formattedContent.toString(), true);

            mailSender.send(mimeMessage);
        } else {
            System.err.println("Invalid Email, no E-Mail sent.");
        }
    }

    public void sendCustomerConfirmationChangedEmail(CustomerDtos.ProfileDto customerProfileDto) throws MessagingException {

        String username = customerProfileDto.getUsername();
        String email = customerProfileDto.getEmail();
        String registrationNumber = customerProfileDto.getRegistrationNumber();

        if (InputValidation.isEmailValid(email)) {
            StringBuilder formattedContent = new StringBuilder();
            formattedContent.append("Sehr geehrte/r KundIn %s,<br><br>".formatted(username));
            formattedContent.append("Sie haben Ihr Email-Adresse geändert.<br>");
            formattedContent.append("<a href=\"http://localhost:18086/#login\" target=\"_blank\" style=\"display: inline-block; padding: 10px 20px; background-color: #b2899f; color: black; text-decoration: none; border-radius: 5px;\">Zum Einloggen</a><br><br>");
            formattedContent.append("Ihr Registrierungsnummer ist: %s".formatted(registrationNumber));
            formattedContent.append("<br><br>Mit freundlichen Grüßen<br>Ihr VAG-Team");

            MimeMessage mimeMessage = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, true, "UTF-8");

            helper.setFrom(useEmail);
            helper.setTo(email);
            helper.setSubject("Ihr Email wurde erfolgreich aktualisiert!");
            helper.setText(formattedContent.toString(), true);

            mailSender.send(mimeMessage);
        } else {
            System.err.println("Invalid Email, no E-Mail sent.");
        }
    }

    public void sendCustomerConfirmationChangedPassword(CustomerDtos.ProfileDto customerProfileDto) throws MessagingException {

        String username = customerProfileDto.getUsername();
        String email = customerProfileDto.getEmail();
        String registrationNumber = customerProfileDto.getRegistrationNumber();

        if (InputValidation.isEmailValid(email)) {
            StringBuilder formattedContent = new StringBuilder();
            formattedContent.append("Sehr geehrte/r KundIn %s,<br><br>".formatted(username));
            formattedContent.append("Sie haben Ihr Passwort geändert.<br>");
            formattedContent.append("<a href=\"http://localhost:18086/#login\" target=\"_blank\" style=\"display: inline-block; padding: 10px 20px; background-color: #b2899f; color: black; text-decoration: none; border-radius: 5px;\">Zum Einloggen</a><br><br>");
            formattedContent.append("Ihr Registrierungsnummer ist: %s".formatted(registrationNumber));
            formattedContent.append("<br><br>Mit freundlichen Grüßen<br>Ihr VAG-Team");

            MimeMessage mimeMessage = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, true, "UTF-8");

            helper.setFrom(useEmail);
            helper.setTo(email);
            helper.setSubject("Ihr Passwort wurde erfolgreich aktualisiert!");
            helper.setText(formattedContent.toString(), true);

            mailSender.send(mimeMessage);
        } else {
            System.err.println("Invalid Email, no E-Mail sent.");
        }
    }

    public void sendPasswordRecoveryEmail(User user) throws MessagingException {
        String username = user.getUsername();
        String email = user.getEmail();
        String registrationNumber = user.getRegistrationNumber();

        if (InputValidation.isEmailValid(email)) {
            StringBuilder formattedContent = new StringBuilder();
            formattedContent.append("Sehr geehrte/r KundIn %s,<br><br>".formatted(username));
            formattedContent.append("Um Ihr Passwort zu ändern, klicken Sie hier:<br>");
            formattedContent.append("<a href=\"http://localhost:18086/#login\" target=\"_blank\" style=\"display: inline-block; padding: 10px 20px; background-color: #b2899f; color: black; text-decoration: none; border-radius: 5px;\">Passwort ändern</a><br><br>");
            formattedContent.append("Ihr Registrierungsnummer ist: %s".formatted(registrationNumber));
            formattedContent.append("<br><br>Mit freundlichen Grüßen<br>Ihr VAG-Team");

            MimeMessage mimeMessage = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, true, "UTF-8");

            helper.setFrom(useEmail);
            helper.setTo(email);
            helper.setSubject("Anfrage zur Passwortänderung");
            helper.setText(formattedContent.toString(), true);

            mailSender.send(mimeMessage);
        } else {
            System.err.println("Invalid Email, no E-Mail sent.");
        }
    }
}

