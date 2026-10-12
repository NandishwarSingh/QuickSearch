import { useEffect, useRef, useState } from "react";
import { Button, Dialog, Field, Input } from "../hosanna";
import type { EngineError } from "../lib/engine";
import { tildify } from "../lib/format";
import type { Hit } from "../lib/types";

interface Props {
  hit: Hit | null;
  home: string;
  onClose: () => void;
  onRename: (hit: Hit, name: string) => Promise<void>;
}

export function RenameDialog({ hit, home, onClose, onRename }: Props) {
  const [name, setName] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const inputRef = useRef<HTMLInputElement>(null);
  const target = useRef<Hit | null>(null);
  if (hit) target.current = hit;

  useEffect(() => {
    if (!hit) return;
    setName(hit.name);
    setError(null);
    // Select the name without its extension, the way Finder does.
    requestAnimationFrame(() => {
      const el = inputRef.current;
      if (!el) return;
      const dot = hit.kind === "folder" ? -1 : hit.name.lastIndexOf(".");
      el.setSelectionRange(0, dot > 0 ? dot : hit.name.length);
    });
  }, [hit]);

  const submit = async () => {
    const current = target.current;
    if (!current) return;
    setBusy(true);
    try {
      await onRename(current, name);
      onClose();
    } catch (e) {
      setError((e as EngineError).message);
    } finally {
      setBusy(false);
    }
  };

  return (
    <Dialog
      open={hit != null}
      onOpenChange={(open) => !open && onClose()}
      title="Rename"
      description={target.current ? `In ${tildify(target.current.dir, home)}` : undefined}
      footer={
        <>
          <Button variant="ghost" onClick={onClose}>
            Cancel
          </Button>
          <Button variant="primary" loading={busy} onClick={submit} disabled={!name.trim() || name === target.current?.name}>
            Rename
          </Button>
        </>
      }
    >
      <form
        onSubmit={(e) => {
          e.preventDefault();
          submit();
        }}
      >
        <Field label="New name" error={error} required>
          <Input
            ref={inputRef}
            value={name}
            data-hos-autofocus=""
            onChange={(e) => {
              setName(e.target.value);
              setError(null);
            }}
            spellCheck={false}
            autoComplete="off"
          />
        </Field>
      </form>
    </Dialog>
  );
}
