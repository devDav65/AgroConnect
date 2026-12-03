package tg.agriconnect.catalog.application;

import java.math.BigDecimal;
import java.math.RoundingMode;
import tg.agriconnect.catalog.domain.Unit;

/** Facteur vers le kg au format JSON des quantités : chaîne décimale à 3 décimales. */
public final class KgFactors {

    private KgFactors() {}

    public static String format(BigDecimal factor) {
        return factor == null
                ? null
                : factor.setScale(Unit.KG_FACTOR_SCALE, RoundingMode.UNNECESSARY)
                        .toPlainString();
    }
}
