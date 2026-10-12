import { useState } from "react";
import { Button, IconButton } from "../hosanna";
import { tildify } from "../lib/format";
import type { Status } from "../lib/types";
import { HeroMorph } from "./HeroMorph";
import { FolderPlusIcon, MinusIcon } from "./icons";

interface Props {
  status: Status;
  onStart: (roots: string[]) => Promise<void>;
  pickFolder: () => Promise<string | null>;
}

/** First run: choose what to index. The defaults are the home folder and Applications. */
export function Onboarding({ status, onStart, pickFolder }: Props) {
  const [roots, setRoots] = useState<string[]>(status.roots);
  const [busy, setBusy] = useState(false);

  const add = async () => {
    const picked = await pickFolder();
    if (picked && !roots.includes(picked)) setRoots([...roots, picked]);
  };

  return (
    <main className="onboarding">
      <HeroMorph />
      <h1 className="onboarding__title">Choose what QuickSearch should index</h1>
      <p className="onboarding__lead">
        It reads file and folder names only, never what's inside them, and keeps the index on this Mac. macOS may ask once
        for permission to look in Documents, Desktop and Downloads.
      </p>
      <ul className="roots onboarding__roots">
        {roots.map((r) => (
          <li key={r} className="roots__item">
            <span className="roots__path">{r === status.home ? `Home folder (${r})` : tildify(r, status.home)}</span>
            <IconButton label={`Don't index ${tildify(r, status.home)}`} size="sm" onClick={() => setRoots(roots.filter((x) => x !== r))}>
              <MinusIcon />
            </IconButton>
          </li>
        ))}
      </ul>
      <div className="onboarding__actions">
        <Button onClick={add}>
          <FolderPlusIcon width={15} height={15} />
          Add folder
        </Button>
        <Button
          variant="primary"
          size="lg"
          disabled={roots.length === 0}
          loading={busy}
          onClick={async () => {
            setBusy(true);
            try {
              await onStart(roots);
            } finally {
              setBusy(false);
            }
          }}
        >
          Start indexing
        </Button>
      </div>
      <p className="onboarding__note">Library, node_modules, .git and other noisy folders are skipped.</p>
    </main>
  );
}
