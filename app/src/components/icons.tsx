import type { SVGProps } from "react";
import type { Kind } from "../lib/types";

type IconProps = SVGProps<SVGSVGElement>;

function Icon({ d, ...props }: IconProps & { d: string }) {
  return (
    <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth={1.6} strokeLinecap="round" strokeLinejoin="round" aria-hidden="true" {...props}>
      <path d={d} />
    </svg>
  );
}

const KIND_PATHS: Record<Kind, string> = {
  folder: "M3.5 7.5a2 2 0 0 1 2-2h3.6l1.8 2h7.6a2 2 0 0 1 2 2v7.5a2 2 0 0 1-2 2h-13a2 2 0 0 1-2-2z",
  document: "M7 3.5h6.5l4.5 4.5v11a1.5 1.5 0 0 1-1.5 1.5h-9.5a1.5 1.5 0 0 1-1.5-1.5v-14a1.5 1.5 0 0 1 1.5-1.5zM13.5 3.5v4.5h4.5M9 13h6M9 16.5h4",
  image: "M5 5h14a1.5 1.5 0 0 1 1.5 1.5v11a1.5 1.5 0 0 1-1.5 1.5h-14a1.5 1.5 0 0 1-1.5-1.5v-11a1.5 1.5 0 0 1 1.5-1.5zM3.8 16.2l4.7-4.7 3.5 3.5 2.5-2.5 5.6 5.6M15.5 8.6v.01",
  audio: "M9 17.5v-11l10-2v11M9 17.5a2.5 2.5 0 1 1-5 0 2.5 2.5 0 0 1 5 0zM19 15.5a2.5 2.5 0 1 1-5 0 2.5 2.5 0 0 1 5 0z",
  video: "M5 6.5h9a1.5 1.5 0 0 1 1.5 1.5v8a1.5 1.5 0 0 1-1.5 1.5h-9a1.5 1.5 0 0 1-1.5-1.5v-8a1.5 1.5 0 0 1 1.5-1.5zM15.5 10.5l5-2.8v8.6l-5-2.8",
  code: "M8.5 8l-4 4 4 4M15.5 8l4 4-4 4M13.5 5.5l-3 13",
  archive: "M4.5 8h15v10.5a1.5 1.5 0 0 1-1.5 1.5h-12a1.5 1.5 0 0 1-1.5-1.5zM3.5 4.5h17v3.5h-17zM10 11.5h4",
  app: "M6 4h12a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2h-12a2 2 0 0 1-2-2v-12a2 2 0 0 1 2-2zM8.5 15.5l3.5-7 3.5 7M9.8 13h4.4",
  other: "M7 3.5h6.5l4.5 4.5v11a1.5 1.5 0 0 1-1.5 1.5h-9.5a1.5 1.5 0 0 1-1.5-1.5v-14a1.5 1.5 0 0 1 1.5-1.5zM13.5 3.5v4.5h4.5",
};

export function KindIcon({ kind, ...props }: IconProps & { kind: Kind }) {
  return <Icon d={KIND_PATHS[kind] ?? KIND_PATHS.other} {...props} />;
}

export const UndoIcon = (p: IconProps) => <Icon d="M9 14l-4.5-4.5L9 5M4.5 9.5h9.5a5.5 5.5 0 0 1 0 11h-3" {...p} />;
export const RedoIcon = (p: IconProps) => <Icon d="M15 14l4.5-4.5L15 5M19.5 9.5h-9.5a5.5 5.5 0 0 0 0 11h3" {...p} />;
export const OpenIcon = (p: IconProps) => <Icon d="M13.5 4.5h6v6M19.5 4.5l-8 8M17.5 13.5v5a1.5 1.5 0 0 1-1.5 1.5h-10.5a1.5 1.5 0 0 1-1.5-1.5v-10.5a1.5 1.5 0 0 1 1.5-1.5h5" {...p} />;
export const RevealIcon = (p: IconProps) => <Icon d="M3.5 7.5a2 2 0 0 1 2-2h3.6l1.8 2h7.6a2 2 0 0 1 2 2v7.5a2 2 0 0 1-2 2h-13a2 2 0 0 1-2-2zM13.2 15.2a2.3 2.3 0 1 1-1.4-4.4 2.3 2.3 0 0 1 1.4 4.4zM13.3 15.3l1.7 1.7" {...p} />;
export const CopyIcon = (p: IconProps) => <Icon d="M9 9h9.5a1.5 1.5 0 0 1 1.5 1.5v8a1.5 1.5 0 0 1-1.5 1.5h-8a1.5 1.5 0 0 1-1.5-1.5zM15 9v-3.5a1.5 1.5 0 0 0-1.5-1.5h-8a1.5 1.5 0 0 0-1.5 1.5v8a1.5 1.5 0 0 0 1.5 1.5h3.5" {...p} />;
export const RenameIcon = (p: IconProps) => <Icon d="M4 19.5h4l10.5-10.5a2.1 2.1 0 0 0-3-3l-10.5 10.5zM14 7.5l3 3" {...p} />;
export const HideIcon = (p: IconProps) => <Icon d="M3.5 12s3-6 8.5-6c1.6 0 3 .5 4.2 1.2M20.5 12s-3 6-8.5 6c-1.6 0-3-.5-4.2-1.2M10 10a2.8 2.8 0 0 1 4 4M4.5 19.5l15-15" {...p} />;
export const PlusIcon = (p: IconProps) => <Icon d="M12 5v14M5 12h14" {...p} />;
export const MinusIcon = (p: IconProps) => <Icon d="M5 12h14" {...p} />;
export const RefreshIcon = (p: IconProps) => <Icon d="M19.5 12a7.5 7.5 0 1 1-2.2-5.3M19.5 4.5v4h-4" {...p} />;
export const CloseIcon = (p: IconProps) => <Icon d="M6.5 6.5l11 11m0-11l-11 11" {...p} />;
export const StopIcon = (p: IconProps) => <Icon d="M7.5 6.5h9a1 1 0 0 1 1 1v9a1 1 0 0 1-1 1h-9a1 1 0 0 1-1-1v-9a1 1 0 0 1 1-1z" {...p} />;
export const TreeIcon = (p: IconProps) => <Icon d="M9.5 4h5v3.5h-5zM3.5 16.5h5v3.5h-5zM15.5 16.5h5v3.5h-5zM12 7.5v4.5M6 16.5v-4.5h12v4.5" {...p} />;
export const StackIcon = (p: IconProps) => <Icon d="M4 8l8-4 8 4-8 4zM4 12l8 4 8-4M4 16l8 4 8-4" {...p} />;
export const FolderPlusIcon = (p: IconProps) => <Icon d="M3.5 7.5a2 2 0 0 1 2-2h3.6l1.8 2h7.6a2 2 0 0 1 2 2v7.5a2 2 0 0 1-2 2h-13a2 2 0 0 1-2-2zM12 11v5M9.5 13.5h5" {...p} />;
export const InfoIcon = (p: IconProps) => <Icon d="M12 20.5a8.5 8.5 0 1 1 0-17 8.5 8.5 0 0 1 0 17zM12 11v5M12 8v.01" {...p} />;
