package dev.cjber.mineheimwilds.sea;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;
import net.minecraft.world.phys.Vec3;

/** The path the serpent's head has taken. Its body lies along it like a rope. */
final class Trail {
  private static final double STEP = 0.25;

  private final double length;
  private Deque<Vec3> points = new ArrayDeque<>();
  private Vec3 head;

  /** Starts with the body hanging down behind the head to this depth, and level from there. */
  Trail(Vec3 head, Vec3 back, double depth, double length) {
    this.head = head;
    this.length = length;
    Vec3 level = back.scale(STEP);
    Vec3 down = back.scale(0.3).add(0, -1, 0).normalize().scale(STEP);
    Vec3 point = head;
    for (double at = STEP; at <= length; at += STEP) {
      point = point.add(point.y > depth ? down : level);
      points.addLast(point);
    }
  }

  Vec3 head() {
    return head;
  }

  void follow(Vec3 next) {
    // A head that pulls back takes up the slack instead of leaving a loop behind it.
    while (points.size() > 2) {
      Iterator<Vec3> newest = points.iterator();
      Vec3 first = newest.next();
      Vec3 second = newest.next();
      if (next.distanceTo(second) >= first.distanceTo(second)) {
        break;
      }
      points.removeFirst();
    }
    head = next;
    if (next.distanceTo(points.getFirst()) >= STEP) {
      points.addFirst(next);
    }
    double run = 0;
    int kept = 0;
    Vec3 last = head;
    for (Vec3 point : points) {
      run += last.distanceTo(point);
      last = point;
      kept++;
      if (run > length) {
        break;
      }
    }
    while (points.size() > kept) {
      points.removeLast();
    }
  }

  /** Carries the whole path along with the vessel the serpent rises beside. */
  void shift(Vec3 by) {
    if (by.lengthSqr() > 0) {
      List<Vec3> moved = new ArrayList<>(points.size());
      points.forEach(point -> moved.add(point.add(by)));
      points = new ArrayDeque<>(moved);
      head = head.add(by);
    }
  }

  /** The point this far back along the path. */
  Vec3 at(double distance) {
    double left = Math.max(0, distance);
    Vec3 last = head;
    Vec3 direction = Vec3.ZERO;
    for (Vec3 point : points) {
      double step = last.distanceTo(point);
      if (step > 1.0E-4) {
        direction = point.subtract(last).scale(1 / step);
        if (left <= step) {
          return last.add(direction.scale(left));
        }
      }
      left -= step;
      last = point;
    }
    return last.add(direction.scale(left));
  }

  /** The same point with the sharp corners of the path rounded off. */
  Vec3 smooth(double distance) {
    return at(distance - 0.8).add(at(distance)).add(at(distance + 0.8)).scale(1 / 3.0);
  }
}
