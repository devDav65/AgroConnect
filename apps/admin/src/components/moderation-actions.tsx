'use client';

import { useTranslations } from 'next-intl';
import { ConfirmAction } from '@/components/reason-dialog';
import { closeDisputeAction } from '@/app/(app)/disputes/actions';
import { moderateReportAction } from '@/app/(app)/reports/actions';
import {
  approveVerificationAction,
  rejectVerificationAction,
} from '@/app/(app)/verifications/actions';
import type { ReportAction } from '@/lib/moderation';
import { conclusionSchema, dismissalNoteSchema, moderationReasonSchema } from '@/lib/schemas';

/** Décision sur une demande de vérification : valider, ou refuser avec un motif. */
export function VerificationDecision({ id, name }: { id: string; name: string }) {
  const t = useTranslations('Verifications');
  return (
    <div className="flex flex-wrap gap-2">
      <ConfirmAction
        withReason={false}
        label={t('approve')}
        title={t('approveTitle', { name })}
        description={t('approveDescription')}
        action={() => approveVerificationAction(id)}
      />
      <ConfirmAction
        destructive
        label={t('reject')}
        title={t('rejectTitle', { name })}
        description={t('rejectDescription')}
        schema={moderationReasonSchema}
        reasonLabel={t('rejectReason')}
        maxLength={300}
        action={(reason) => rejectVerificationAction(id, { reason })}
      />
    </div>
  );
}

/** Mesures proposées pour un signalement ouvert (calculées par `reportActionsFor`). */
export function ReportDecision({
  id,
  actions,
  reportedName,
}: {
  id: string;
  actions: ReportAction[];
  reportedName: string;
}) {
  const t = useTranslations('Reports');
  return (
    <div className="flex flex-wrap gap-2">
      {actions.map((action) =>
        action === 'dismissal' ? (
          <ConfirmAction
            key={action}
            label={t('dismiss')}
            title={t('dismissTitle')}
            description={t('dismissDescription')}
            schema={dismissalNoteSchema}
            reasonLabel={t('dismissNote')}
            action={(reason) => moderateReportAction(id, action, { reason })}
          />
        ) : (
          <ConfirmAction
            key={action}
            destructive
            label={t(`${action}.label`)}
            title={t(`${action}.title`, { name: reportedName })}
            description={t(`${action}.description`)}
            schema={moderationReasonSchema}
            reasonLabel={t(`${action}.reason`)}
            maxLength={300}
            action={(reason) => moderateReportAction(id, action, { reason })}
          />
        ),
      )}
    </div>
  );
}

/** Clôture d'un litige avec une conclusion montrée aux deux parties. */
export function DisputeClosing({ id }: { id: string }) {
  const t = useTranslations('Disputes');
  return (
    <div className="flex flex-wrap gap-2">
      {(['resolution', 'rejection'] as const).map((outcome) => (
        <ConfirmAction
          key={outcome}
          destructive={outcome === 'rejection'}
          label={t(`${outcome}.label`)}
          title={t(`${outcome}.title`)}
          description={t(`${outcome}.description`)}
          schema={conclusionSchema}
          reasonLabel={t('conclusion')}
          maxLength={1000}
          action={(reason) => closeDisputeAction(id, outcome, { reason })}
        />
      ))}
    </div>
  );
}
