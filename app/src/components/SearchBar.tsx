import { forwardRef, type KeyboardEvent } from "react";
import { IconButton, Kbd } from "../hosanna";
import { CloseIcon } from "./icons";
import { StatusGlyph, type GlyphState } from "./StatusGlyph";

interface Props {
  value: string;
  onChange: (value: string) => void;
  onKeyDown: (event: KeyboardEvent<HTMLInputElement>) => void;
  glyph: GlyphState;
  listId: string;
  activeOptionId?: string;
  expanded: boolean;
}

/** The search field, written as a combobox: focus stays here and the arrow keys move through the results. */
export const SearchBar = forwardRef<HTMLInputElement, Props>(function SearchBar(
  { value, onChange, onKeyDown, glyph, listId, activeOptionId, expanded },
  ref,
) {
  return (
    <div className="search-bar">
      <span className="search-bar__glyph" data-state={glyph}>
        <StatusGlyph state={glyph} />
      </span>
      <input
        ref={ref}
        className="search-bar__input"
        type="text"
        role="combobox"
        aria-label="Search files and folders"
        aria-controls={listId}
        aria-expanded={expanded}
        aria-autocomplete="list"
        aria-activedescendant={activeOptionId}
        placeholder="Search files and folders"
        autoComplete="off"
        autoCorrect="off"
        autoCapitalize="off"
        spellCheck={false}
        value={value}
        onChange={(e) => onChange(e.target.value)}
        onKeyDown={onKeyDown}
        autoFocus
      />
      {value ? (
        <IconButton label="Clear search" size="sm" onClick={() => onChange("")} tooltipSide="bottom">
          <CloseIcon />
        </IconButton>
      ) : (
        <span className="search-bar__hint" aria-hidden="true">
          <Kbd>⌘</Kbd>
          <Kbd>K</Kbd>
        </span>
      )}
    </div>
  );
});
