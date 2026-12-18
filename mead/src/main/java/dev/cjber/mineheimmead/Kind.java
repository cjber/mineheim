package dev.cjber.mineheimmead;

import net.minecraft.util.StringRepresentable;

/** What a fermenter holds. EMPTY is the only kind with nothing in it. */
public enum Kind implements StringRepresentable {
  EMPTY("empty"),
  HEALING("healing"),
  SWIFTNESS("swiftness"),
  WARDING("warding");

  private final String name;

  Kind(String name) {
    this.name = name;
  }

  @Override
  public String getSerializedName() {
    return name;
  }
}
