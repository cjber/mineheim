package dev.cjber.mineheimportals;

import net.minecraft.util.StringRepresentable;

/** The horizontal position of a portal part as seen by someone facing its front. */
public enum PortalColumn implements StringRepresentable {
  LEFT("left"),
  MIDDLE("middle"),
  RIGHT("right");

  private final String name;

  PortalColumn(String name) {
    this.name = name;
  }

  @Override
  public String getSerializedName() {
    return name;
  }
}
