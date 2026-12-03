package tg.agriconnect.catalog.admin;

import tg.agriconnect.common.audit.AuditAction;

/** Modifications des référentiels, consignées dans {@code audit_logs}. */
enum CatalogAuditAction implements AuditAction {
    CATEGORY_CREATED,
    CATEGORY_UPDATED,
    CATEGORY_ACTIVATED,
    CATEGORY_DEACTIVATED,
    PRODUCT_CREATED,
    PRODUCT_UPDATED,
    PRODUCT_ACTIVATED,
    PRODUCT_DEACTIVATED,
    UNIT_CREATED,
    UNIT_UPDATED,
    UNIT_ACTIVATED,
    UNIT_DEACTIVATED;

    @Override
    public String code() {
        return name();
    }
}
