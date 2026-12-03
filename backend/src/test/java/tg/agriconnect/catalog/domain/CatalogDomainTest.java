package tg.agriconnect.catalog.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import tg.agriconnect.catalog.LocalizedText;
import tg.agriconnect.common.error.BusinessException;

class CatalogDomainTest {

    private static Names fr(String name) {
        return Names.of(new LocalizedText(name, null, null));
    }

    @Test
    void namesAreTrimmedAndEmptyTranslationsFallBackToFrench() {
        Names names = Names.of(new LocalizedText("  Patate   douce ", "   ", " Test "));
        assertThat(names.fr()).isEqualTo("Patate douce");
        assertThat(names.ee()).isNull();
        assertThat(names.kbp()).isEqualTo("Test");
    }

    @Test
    void frenchNameIsRequired() {
        assertThatThrownBy(() -> fr("  ")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> fr("x".repeat(81))).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void codesAreStableUppercaseIdentifiers() {
        assertThat(new Category("LEAFY_VEGETABLES", fr("Légumes feuilles"), 1).getCode())
                .isEqualTo("LEAFY_VEGETABLES");
        assertThatThrownBy(() -> new Category("légumes", fr("Légumes"), 1))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Unit("K".repeat(33), fr("Trop long"), null, 1))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void unitFactorMustBePositiveWhenPresent() {
        assertThat(new Unit("BASIN", fr("Bassine"), null, 1).getKgFactor()).isNull();
        assertThat(new Unit("BAG_50KG", fr("Sac de 50 kg"), new BigDecimal("50"), 1).getKgFactor())
                .isEqualByComparingTo("50");
        assertThatThrownBy(() -> new Unit("ZERO", fr("Zéro"), BigDecimal.ZERO, 1))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void anActiveProductNeedsAnActiveCategory() {
        Category cereals = new Category("CEREALS", fr("Céréales"), 1);
        Category spices = new Category("SPICES", fr("Épices"), 2);
        Product maize = new Product(cereals, "MAIZE", fr("Maïs"), 1);

        spices.setActive(false);
        assertThatThrownBy(() -> new Product(spices, "GINGER", fr("Gingembre"), 1))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(CatalogErrorCode.CATEGORY_INACTIVE);
        assertThatThrownBy(() -> maize.update(spices, fr("Maïs"), 1)).isInstanceOf(BusinessException.class);

        // Un produit désactivé peut être rangé dans une catégorie désactivée, mais pas réactivé.
        maize.deactivate();
        maize.update(spices, fr("Maïs"), 1);
        assertThat(maize.getCategoryId()).isEqualTo(spices.getId());
        assertThatThrownBy(() -> maize.activate(spices)).isInstanceOf(BusinessException.class);
        spices.setActive(true);
        maize.activate(spices);
        assertThat(maize.isActive()).isTrue();
    }
}
