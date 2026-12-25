package dev.cjber.mineheimwilds.sea;

import java.util.List;

/** A level that knows its serpents, so their bodies can be hit without a search. */
public interface SerpentLevel {
  List<Serpent> mineheim_wilds$serpents();
}
