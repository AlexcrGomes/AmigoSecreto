import { Switch as GlassSwitch } from 'glisse';
import { useId } from 'react';

interface SwitchProps {
  label: string;
  hint?: string;
  checked: boolean;
  disabled?: boolean;
  onChange: (checked: boolean) => void;
}

/** Chave liga/desliga da Glisse com rótulo e explicação ligados a ela; a área de toque tem 44 px. */
export function Switch({ label, hint, checked, disabled, onChange }: SwitchProps) {
  const id = useId();
  const hintId = `${id}-dica`;
  return (
    <div>
      <div className="flex min-h-11 items-center justify-between gap-4">
        <label
          htmlFor={id}
          className="flex min-h-11 flex-1 cursor-pointer items-center font-semibold text-text"
        >
          {label}
        </label>
        <GlassSwitch
          id={id}
          checked={checked}
          disabled={disabled}
          onCheckedChange={onChange}
          aria-describedby={hint ? hintId : undefined}
          className="shrink-0"
        />
      </div>
      {hint && (
        <p id={hintId} className="mt-1 text-sm text-text-muted">
          {hint}
        </p>
      )}
    </div>
  );
}
