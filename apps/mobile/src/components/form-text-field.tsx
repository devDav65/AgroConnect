import type { ComponentProps } from 'react';
import { useController, type Control, type FieldPath, type FieldValues } from 'react-hook-form';
import { useFieldError } from '@/lib/problem-message';
import { TextField } from './ui';

type Props<T extends FieldValues> = Omit<
  ComponentProps<typeof TextField>,
  'value' | 'onChangeText' | 'onBlur' | 'error'
> & { control: Control<T>; name: FieldPath<T> };

/** `TextField` relié à react-hook-form ; l'erreur zod (clé) est traduite. */
export function FormTextField<T extends FieldValues>({ control, name, ...props }: Props<T>) {
  const {
    field: { value, onChange, onBlur, ref },
    fieldState: { error },
  } = useController({ control, name });
  const fieldError = useFieldError();
  return (
    <TextField
      {...props}
      value={value ?? ''}
      onChangeText={onChange}
      onBlur={onBlur}
      ref={ref}
      error={fieldError(error?.message)}
    />
  );
}
