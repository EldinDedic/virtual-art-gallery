package at.spengergasse.VAG_Diplomarbeit.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Embeddable
@Getter
@Setter
public class ArtworkDetails {
    public enum ArtworkType {
        ORIGINAL, PRINT, REPRODUCTION
    }

    @Size(max = 255)
    @Column(name = "weight")
    private String weight;

    @Size(max = 255)
    @Column(name = "creation_place")
    private String creationPlace;

    @Size(max = 4000)
    @Column(name = "creation_story", length = 4000)
    private String creationStory;

    @Size(max = 255)
    @Column(name = "art_style")
    private String artStyle;

    @Size(max = 255)
    @Column(name = "motif")
    private String motif;

    @Size(max = 255)
    @Column(name = "picture_support")
    private String pictureSupport;

    @Size(max = 255)
    @Column(name = "dominant_colors")
    private String dominantColors;

    @Size(max = 255)
    @Column(name = "framing")
    private String framing;

    @Enumerated(EnumType.STRING)
    @Column(name = "artwork_type", length = 16)
    private ArtworkType artworkType;

    @Column(name = "unique_piece")
    private Boolean uniquePiece;

    @Column(name = "signed")
    private Boolean signed;

    @Size(max = 255)
    @Column(name = "signature_position")
    private String signaturePosition;

    @Column(name = "certificate_available")
    private Boolean certificateAvailable;

    @Size(max = 255)
    @Column(name = "edition")
    private String edition;

    @Size(max = 255)
    @Column(name = "previous_owner")
    private String previousOwner;

    @Size(max = 4000)
    @Column(name = "exhibition_history", length = 4000)
    private String exhibitionHistory;

    @Size(max = 4000)
    @Column(name = "literature_references", length = 4000)
    private String literatureReferences;

    @Size(max = 255)
    @Column(name = "work_condition")
    private String condition;

    @Size(max = 4000)
    @Column(name = "damage", length = 4000)
    private String damage;

    @Size(max = 4000)
    @Column(name = "restorations", length = 4000)
    private String restorations;

    @Size(max = 4000)
    @Column(name = "wear", length = 4000)
    private String wear;

    @Size(max = 255)
    @Column(name = "frame_condition")
    private String frameCondition;

    @Size(max = 4000)
    @Column(name = "condition_report", length = 4000)
    private String conditionReport;

    @Size(max = 4000)
    @Column(name = "care_instructions", length = 4000)
    private String careInstructions;

    @Size(max = 4000)
    @Column(name = "recommended_environment", length = 4000)
    private String recommendedEnvironment;
}
