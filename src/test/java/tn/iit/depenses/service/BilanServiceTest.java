package tn.iit.depenses.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tn.iit.depenses.domain.Membre;
import tn.iit.depenses.repository.OperationRepository;
import tn.iit.depenses.repository.projection.TotalCategorie;
import tn.iit.depenses.service.dto.RepartitionCategorie;
import tn.iit.depenses.service.dto.TotalMensuel;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static tn.iit.depenses.support.Fabrique.membre;

/**
 * Tests unitaires de la partie « bilan mensuel » (BilanService).
 * <p>
 * Le repository est simulé avec Mockito : aucune base de données n'est utilisée,
 * on vérifie uniquement la logique de calcul du service (solde, arrondi, pourcentages).
 */
@ExtendWith(MockitoExtension.class)
class BilanServiceTest {
    private static final YearMonth NOVEMBRE = YearMonth.of(2026, 11);
    private static final LocalDate PREMIER_NOVEMBRE = LocalDate.of(2026, 11, 1);
    private static final LocalDate TRENTE_NOVEMBRE = LocalDate.of(2026, 11, 30);

    @Mock
    private OperationRepository operations;   // dépendance simulée

    @InjectMocks
    private BilanService bilanService;        // classe testée

    private final Membre ali = membre(1L, "Ali");

    @Test
    void le_solde_est_egal_aux_revenus_moins_les_depenses() {
        // 1. Préparer : la base « renvoie » 1000 DT de revenus et 300,5 DT de dépenses pour novembre
        when(operations.totalRevenus(ali, PREMIER_NOVEMBRE, TRENTE_NOVEMBRE)).thenReturn(new BigDecimal("1000"));
        when(operations.totalDepenses(ali, PREMIER_NOVEMBRE, TRENTE_NOVEMBRE)).thenReturn(new BigDecimal("300.5"));

        // 2. Exécuter
        TotalMensuel bilan = bilanService.calculerTotalMensuel(ali, NOVEMBRE);

        // 3. Vérifier : montants à 3 décimales (millimes) et solde = revenus - dépenses
        assertThat(bilan.totalRevenus()).isEqualTo(new BigDecimal("1000.000"));
        assertThat(bilan.totalDepenses()).isEqualTo(new BigDecimal("300.500"));
        assertThat(bilan.solde()).isEqualTo(new BigDecimal("699.500"));
    }

    @Test
    void un_mois_sans_operation_donne_des_totaux_a_zero() {
        // 1. Préparer : SUM renvoie null quand il n'y a aucune opération dans le mois
        when(operations.totalRevenus(ali, PREMIER_NOVEMBRE, TRENTE_NOVEMBRE)).thenReturn(null);
        when(operations.totalDepenses(ali, PREMIER_NOVEMBRE, TRENTE_NOVEMBRE)).thenReturn(null);

        // 2. Exécuter
        TotalMensuel bilan = bilanService.calculerTotalMensuel(ali, NOVEMBRE);

        // 3. Vérifier : pas de NullPointerException, tout vaut 0
        assertThat(bilan.totalRevenus()).isEqualTo(new BigDecimal("0.000"));
        assertThat(bilan.totalDepenses()).isEqualTo(new BigDecimal("0.000"));
        assertThat(bilan.solde()).isEqualTo(new BigDecimal("0.000"));
    }

    @Test
    void la_repartition_calcule_le_pourcentage_de_chaque_categorie() {
        // 1. Préparer : 150 DT en Alimentation et 50 DT en Transport (total 200 DT)
        when(operations.totauxDepensesParCategorie(ali, PREMIER_NOVEMBRE, TRENTE_NOVEMBRE)).thenReturn(List.of(
                new TotalCategorie("Alimentation", new BigDecimal("150")),
                new TotalCategorie("Transport", new BigDecimal("50"))));

        // 2. Exécuter
        List<RepartitionCategorie> repartition = bilanService.repartitionParCategorie(ali, NOVEMBRE);

        // 3. Vérifier : 150 / 200 = 75 % et 50 / 200 = 25 %
        assertThat(repartition).extracting(RepartitionCategorie::nom)
                .containsExactly("Alimentation", "Transport");
        assertThat(repartition).extracting(RepartitionCategorie::pourcentage)
                .containsExactly(75.0, 25.0);
    }

    @Test
    void une_depense_sans_categorie_apparait_sous_sans_categorie() {
        // 1. Préparer : la base renvoie un nom null pour les dépenses sans catégorie
        when(operations.totauxDepensesParCategorie(ali, PREMIER_NOVEMBRE, TRENTE_NOVEMBRE)).thenReturn(List.of(
                new TotalCategorie(null, new BigDecimal("80"))));

        // 2. Exécuter
        List<RepartitionCategorie> repartition = bilanService.repartitionParCategorie(ali, NOVEMBRE);

        // 3. Vérifier : libellé lisible et 100 % du total
        assertThat(repartition).hasSize(1);
        assertThat(repartition.get(0).nom()).isEqualTo("Sans catégorie");
        assertThat(repartition.get(0).montant()).isEqualTo(new BigDecimal("80.000"));
        assertThat(repartition.get(0).pourcentage()).isEqualTo(100.0);
    }
}
