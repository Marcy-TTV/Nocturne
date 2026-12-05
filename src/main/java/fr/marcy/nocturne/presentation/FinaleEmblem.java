package fr.marcy.nocturne.presentation;

import fr.marcy.nocturne.presentation.ArenaAtmosphere.Scene;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Player;

/** An upright light pattern, oriented separately for each viewer. */
enum FinaleEmblem {
    LANTERN(
            "..###..",
            "..#.#..",
            ".#####.",
            ".#...#.",
            ".#.#.#.",
            ".#...#.",
            ".#####."),
    CLAWS(
            "..#..#..#",
            "..#..#..#",
            ".#..#..#.",
            ".#..#..#.",
            "#..#..#..",
            "#..#..#.."),
    FROST(
            "#...#...#",
            ".#..#..#.",
            "..#.#.#..",
            "#########",
            "..#.#.#..",
            ".#..#..#.",
            "#...#...#"),
    RINGS(
            ".###...###.",
            "#...#.#...#",
            "#....#....#",
            "#...#.#...#",
            ".###...###."),
    SCALES(
            "....#....",
            ".#######.",
            ".#..#..#.",
            "###.#.###",
            ".#..#..#.",
            "...###...");

    record Point(double x, double y) {}
    private final List<Point> points;

    FinaleEmblem(String... rows) {
        var shape = new ArrayList<Point>();
        for (int row = 0; row < rows.length; row++) {
            String line = rows[row];
            for (int column = 0; column < line.length(); column++) {
                if (line.charAt(column) == '#') {
                    shape.add(new Point(column - (line.length() - 1) / 2.0, (rows.length - 1) / 2.0 - row));
                }
            }
        }
        points = List.copyOf(shape);
    }

    static FinaleEmblem forScene(Scene scene) {
        return switch (scene) {
            case VERDICT -> LANTERN;
            case WOLVES -> CLAWS;
            case WHITE_WOLF -> FROST;
            case LOVERS -> RINGS;
            case DRAW -> SCALES;
            default -> null;
        };
    }

    List<Point> points() { return points; }

    void show(Player viewer, Location center, Particle.DustOptions dust, int beat, int intensity) {
        Location eye = viewer.getEyeLocation();
        double towardsX = eye.getX() - center.getX();
        double towardsZ = eye.getZ() - center.getZ();
        double distance = Math.hypot(towardsX, towardsZ);
        double rightX = distance < 0.1 ? 1 : -towardsZ / distance;
        double rightZ = distance < 0.1 ? 0 : towardsX / distance;
        double scale = 0.52 + beat * 0.14;
        double height = center.getY() + 5.8 + beat * 0.48;
        for (Point point : points) {
            double across = point.x() * scale;
            viewer.spawnParticle(Particle.DUST, center.getX() + across * rightX,
                    height + point.y() * scale, center.getZ() + across * rightZ, 1, 0, 0, 0, 0, dust);
        }
        if (intensity > 1 && beat > 0) {
            viewer.spawnParticle(Particle.END_ROD, center.getX(), height, center.getZ(),
                    8, 1.7, 1.1, 1.7, 0.025);
        }
    }
}
