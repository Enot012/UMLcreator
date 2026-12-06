package org.example;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/**
 * Компактная силовая раскладка блоков без иерархии, близкая к квадрату.
 * <ol>
 *   <li>Начальное размещение: обход графа в ширину (связанные блоки рядом), строки по целевой ширине,
 *       выбранной так, чтобы общий вид был близок к квадрату.</li>
 *   <li>Силы: пружины тянут связанные блоки друг к другу, пока между прямоугольниками не останется
 *       зазор {@link #GAP}; слабая гравитация собирает всё к центру; отталкивание убирает наложения.</li>
 *   <li>Финал: снятие наложений, привязка к сетке 10px и «сжатие» к центру по осям, пока есть место.</li>
 * </ol>
 * Шаги 1-3 повторяются для многих начальных расстановок (детерминированные «зёрна»); из получившихся
 * раскладок выбирается лучшая по оценке: число пересечений линий связей (по прямым между центрами блоков),
 * линии, проходящие сквозь чужие блоки, отклонение габаритов от квадрата, площадь и суммарная длина связей.
 * Размеры блоков должны быть кратны 20 — тогда центры блоков лежат на сетке 10px (нужно маршрутизатору).
 */
final class CompactLayout {

    /** Минимальный зазор между блоками: два поля маршрутизатора по 20 + дорожки для линий. */
    static final int GAP = 70;
    static final int ORIGIN = 120;

    /** Точка холста, к которой тянутся все блоки. */
    enum Anchor {
        MIDDLE(0.5, 0.5), TOP_LEFT(0, 0), TOP_RIGHT(1, 0), BOTTOM_LEFT(0, 1), BOTTOM_RIGHT(1, 1);

        final double fx, fy;
        Anchor(double fx, double fy) { this.fx = fx; this.fy = fy; }

        /** Разбирает "top-left", "top_right", "middle", "center", "bottom-right"...; пусто = middle. */
        static Anchor parse(String s) {
            if (s == null || s.isBlank()) return MIDDLE;
            String k = s.trim().toLowerCase().replace('_', '-').replace(' ', '-');
            return switch (k) {
                case "middle", "center", "centre" -> MIDDLE;
                case "top-left", "left-top" -> TOP_LEFT;
                case "top-right", "right-top" -> TOP_RIGHT;
                case "bottom-left", "left-bottom" -> BOTTOM_LEFT;
                case "bottom-right", "right-bottom" -> BOTTOM_RIGHT;
                default -> throw new IllegalArgumentException("Неизвестный центр притяжения: '" + s
                        + "'. Допустимо: top-left, top-right, middle, bottom-left, bottom-right");
            };
        }
    }

    static final class Result {
        final int[] x, y;
        Result(int n) { x = new int[n]; y = new int[n]; }
    }

    private static final int TRIALS = 60;
    /** Желаемое отношение ширины к высоте (как в ручных диаграммах: чуть шире, чем выше) и вес штрафа за отклонение. */
    private static final double TARGET_ASPECT = 1.3;
    private static final double ASPECT_WEIGHT = 15000.0;
    /** Во сколько раз гравитация к углу сильнее, чем к центру. */
    private static final double CORNER_GRAVITY = 3.0;
    /** Вес штрафа за удаление центра масс от выбранного угла (в долях габаритов). */
    private static final double ANCHOR_WEIGHT = 8000.0;

    /**
     * @param w     ширины блоков (кратны 20)
     * @param h     высоты блоков (кратны 20)
     * @param edges связи {a, b, вес}: чем больше вес, тем сильнее блоки притягиваются
     * @param drawn рисуемые линии {a, b}: по ним оценивается число пересечений
     */
    static Result layout(int[] w, int[] h, List<int[]> edges, List<int[]> drawn) {
        return layout(w, h, edges, drawn, 0, Anchor.MIDDLE);
    }

    /** Сколько разных вариантов раскладки доступно (максимальное значение variant = это число минус 1). */
    static int variantCount(int n) {
        return n > 40 ? 15 : TRIALS;
    }

    /**
     * @param variant номер варианта: 0 — лучшая по оценке раскладка (как раньше), чем больше, тем хуже
     *                по оценке и тем сильнее блоки меняют положение; значение за пределами обрезается
     * @param anchor  точка холста, к которой притягиваются блоки
     */
    static Result layout(int[] w, int[] h, List<int[]> edges, List<int[]> drawn, int variant, Anchor anchor) {
        int n = w.length;
        if (n == 0) return new Result(0);
        int trials = variantCount(n);
        List<Object[]> all = new ArrayList<>();
        for (int t = 0; t < trials; t++) {
            java.util.Random rnd = t == 0 ? null : new java.util.Random(7919L * t + 13);
            double rowFactor = t == 0 ? 3.0 : 2.0 + rnd.nextDouble() * 3.0;
            Result r = single(w, h, edges, rnd, rowFactor, anchor);
            all.add(new Object[]{score(r, w, h, drawn, anchor), r});
        }
        all.sort(Comparator.comparingDouble(a -> (Double) a[0]));
        return (Result) all.get(Math.max(0, Math.min(variant, all.size() - 1)))[1];
    }

    private static Result single(int[] w, int[] h, List<int[]> edges, java.util.Random rnd, double rowFactor,
                                 Anchor anchor) {
        int n = w.length;
        Result res = new Result(n);
        double[] cx = new double[n];
        double[] cy = new double[n];
        initialPlacement(w, h, edges, cx, cy, rnd, rowFactor);

        int iterations = 400;
        for (int it = 0; it < iterations; it++) {
            double cooling = 1.0 - (double) it / iterations;
            double k = 0.02 + 0.13 * cooling;
            attract(w, h, edges, cx, cy, k);
            gravity(cx, cy, (0.01 * cooling + 0.002) * (anchor == Anchor.MIDDLE ? 1 : CORNER_GRAVITY), anchor);
            separate(w, h, cx, cy, 2);
        }
        for (int i = 0; i < 300 && separate(w, h, cx, cy, 1) > 0; i++) {
            // досчитываем, пока есть наложения
        }

        // привязка к сетке
        for (int i = 0; i < n; i++) {
            res.x[i] = snap10(cx[i] - w[i] / 2.0);
            res.y[i] = snap10(cy[i] - h[i] / 2.0);
        }
        fixOverlaps(res, w, h);
        squeeze(res, w, h, anchor);
        normalize(res, w, h);
        return res;
    }

    /** Оценка раскладки: чем меньше, тем лучше. */
    private static double score(Result r, int[] w, int[] h, List<int[]> drawn, Anchor anchor) {
        int n = w.length;
        double[] cx = new double[n], cy = new double[n];
        double minX = Double.MAX_VALUE, minY = Double.MAX_VALUE, maxX = 0, maxY = 0;
        for (int i = 0; i < n; i++) {
            cx[i] = r.x[i] + w[i] / 2.0;
            cy[i] = r.y[i] + h[i] / 2.0;
            minX = Math.min(minX, r.x[i]); minY = Math.min(minY, r.y[i]);
            maxX = Math.max(maxX, r.x[i] + w[i]); maxY = Math.max(maxY, r.y[i] + h[i]);
        }
        double width = maxX - minX, height = maxY - minY;
        double anchorPenalty = 0;
        if (anchor != Anchor.MIDDLE) {
            // центр масс блоков должен смещаться в сторону выбранного угла габаритов
            double mx = 0, my = 0;
            for (int i = 0; i < n; i++) { mx += cx[i]; my += cy[i]; }
            mx /= n; my /= n;
            anchorPenalty = ANCHOR_WEIGHT * (Math.abs((mx - minX) / width - anchor.fx)
                    + Math.abs((my - minY) / height - anchor.fy));
        }

        int crossings = 0, through = 0;
        double length = 0;
        for (int i = 0; i < drawn.size(); i++) {
            int[] e = drawn.get(i);
            length += Math.abs(cx[e[0]] - cx[e[1]]) + Math.abs(cy[e[0]] - cy[e[1]]);
            for (int k = 0; k < n; k++) {
                if (k == e[0] || k == e[1]) continue;
                if (segmentHitsRect(cx[e[0]], cy[e[0]], cx[e[1]], cy[e[1]],
                        r.x[k], r.y[k], r.x[k] + w[k], r.y[k] + h[k])) through++;
            }
            for (int j = i + 1; j < drawn.size(); j++) {
                int[] f = drawn.get(j);
                if (e[0] == f[0] || e[0] == f[1] || e[1] == f[0] || e[1] == f[1]) continue;
                if (segmentsCross(cx[e[0]], cy[e[0]], cx[e[1]], cy[e[1]],
                        cx[f[0]], cy[f[0]], cx[f[1]], cy[f[1]])) crossings++;
            }
        }
        return 1000.0 * crossings + 700.0 * through
                + ASPECT_WEIGHT * Math.abs(Math.log(width / height / TARGET_ASPECT))
                + width * height / 8000.0 + length / 20.0 + anchorPenalty;
    }

    private static boolean segmentsCross(double ax, double ay, double bx, double by,
                                         double cx, double cy, double dx, double dy) {
        double d1 = cross(cx, cy, dx, dy, ax, ay), d2 = cross(cx, cy, dx, dy, bx, by);
        double d3 = cross(ax, ay, bx, by, cx, cy), d4 = cross(ax, ay, bx, by, dx, dy);
        return d1 * d2 < 0 && d3 * d4 < 0;
    }

    private static double cross(double ax, double ay, double bx, double by, double px, double py) {
        return (bx - ax) * (py - ay) - (by - ay) * (px - ax);
    }

    /** Пересекает ли отрезок прямоугольник (Лианг-Барски). */
    private static boolean segmentHitsRect(double x0, double y0, double x1, double y1,
                                           double left, double top, double right, double bottom) {
        double t0 = 0, t1 = 1, dx = x1 - x0, dy = y1 - y0;
        double[] p = {-dx, dx, -dy, dy};
        double[] q = {x0 - left, right - x0, y0 - top, bottom - y0};
        for (int i = 0; i < 4; i++) {
            if (p[i] == 0) {
                if (q[i] < 0) return false;
            } else {
                double t = q[i] / p[i];
                if (p[i] < 0) { if (t > t1) return false; t0 = Math.max(t0, t); }
                else { if (t < t0) return false; t1 = Math.min(t1, t); }
            }
        }
        return true;
    }

    private static void initialPlacement(int[] w, int[] h, List<int[]> edges, double[] cx, double[] cy,
                                         java.util.Random rnd, double rowFactor) {
        int n = w.length;
        double[] degree = new double[n];
        List<List<Integer>> adj = new ArrayList<>();
        for (int i = 0; i < n; i++) adj.add(new ArrayList<>());
        for (int[] e : edges) {
            degree[e[0]] += e[2];
            degree[e[1]] += e[2];
            adj.get(e[0]).add(e[1]);
            adj.get(e[1]).add(e[0]);
        }
        // обход в ширину: соседей берём по убыванию суммарной связности (со случайным шумом в вариантах)
        double[] key = new double[n];
        for (int i = 0; i < n; i++) key[i] = rnd == null ? degree[i] : degree[i] * (0.4 + rnd.nextDouble() * 1.2);
        boolean[] seen = new boolean[n];
        List<Integer> order = new ArrayList<>();
        Integer[] byDegree = new Integer[n];
        for (int i = 0; i < n; i++) byDegree[i] = i;
        Arrays.sort(byDegree, Comparator.comparingDouble(i -> -key[i]));
        for (int start : byDegree) {
            if (seen[start]) continue;
            seen[start] = true;
            List<Integer> queue = new ArrayList<>(List.of(start));
            for (int q = 0; q < queue.size(); q++) {
                int v = queue.get(q);
                order.add(v);
                List<Integer> nb = new ArrayList<>(adj.get(v));
                nb.sort(Comparator.comparingDouble(i -> -key[i]));
                for (int u : nb) if (!seen[u]) { seen[u] = true; queue.add(u); }
            }
        }

        double area = 0;
        for (int i = 0; i < n; i++) area += (double) (w[i] + GAP) * (h[i] + GAP);
        double maxRow = Math.max(Arrays.stream(w).max().getAsInt() + GAP, Math.sqrt(area * rowFactor));
        double x = 0, y = 0, rowH = 0;
        for (int v : order) {
            if (x > 0 && x + w[v] > maxRow) {
                x = 0;
                y += rowH + GAP;
                rowH = 0;
            }
            cx[v] = x + w[v] / 2.0;
            cy[v] = y + h[v] / 2.0;
            x += w[v] + GAP;
            rowH = Math.max(rowH, h[v]);
        }
    }

    /** Пружина тянет два прямоугольника друг к другу, пока зазор между ними больше GAP. */
    private static void attract(int[] w, int[] h, List<int[]> edges, double[] cx, double[] cy, double k) {
        for (int[] e : edges) {
            int a = e[0], b = e[1];
            double dx = cx[b] - cx[a], dy = cy[b] - cy[a];
            double sepX = Math.max(0, Math.abs(dx) - (w[a] + w[b]) / 2.0 - GAP);
            double sepY = Math.max(0, Math.abs(dy) - (h[a] + h[b]) / 2.0 - GAP);
            if (sepX == 0 && sepY == 0) continue;
            double f = k * Math.min(1.6, 0.3 + e[2] / 20.0);
            double mx = Math.signum(dx) * sepX * f, my = Math.signum(dy) * sepY * f;
            cx[a] += mx; cy[a] += my;
            cx[b] -= mx; cy[b] -= my;
        }
    }

    /** Точка притяжения: центр масс для MIDDLE, иначе соответствующий угол габаритов центров блоков. */
    private static double[] anchorPoint(double[] cx, double[] cy, Anchor anchor) {
        int n = cx.length;
        if (anchor == Anchor.MIDDLE) {
            double mx = 0, my = 0;
            for (int i = 0; i < n; i++) { mx += cx[i]; my += cy[i]; }
            return new double[]{mx / n, my / n};
        }
        double minX = Double.MAX_VALUE, minY = Double.MAX_VALUE, maxX = -Double.MAX_VALUE, maxY = -Double.MAX_VALUE;
        for (int i = 0; i < n; i++) {
            minX = Math.min(minX, cx[i]); maxX = Math.max(maxX, cx[i]);
            minY = Math.min(minY, cy[i]); maxY = Math.max(maxY, cy[i]);
        }
        return new double[]{minX + (maxX - minX) * anchor.fx, minY + (maxY - minY) * anchor.fy};
    }

    private static void gravity(double[] cx, double[] cy, double g, Anchor anchor) {
        double[] a = anchorPoint(cx, cy, anchor);
        for (int i = 0; i < cx.length; i++) {
            cx[i] += (a[0] - cx[i]) * g;
            cy[i] += (a[1] - cy[i]) * g;
        }
    }

    /** Раздвигает пересекающиеся (с учётом GAP) блоки по оси наименьшего перекрытия. Возвращает число пар. */
    private static int separate(int[] w, int[] h, double[] cx, double[] cy, int passes) {
        int n = w.length, count = 0;
        for (int p = 0; p < passes; p++) {
            count = 0;
            for (int a = 0; a < n; a++) {
                for (int b = a + 1; b < n; b++) {
                    double dx = cx[b] - cx[a], dy = cy[b] - cy[a];
                    double ox = (w[a] + w[b]) / 2.0 + GAP - Math.abs(dx);
                    double oy = (h[a] + h[b]) / 2.0 + GAP - Math.abs(dy);
                    if (ox <= 0 || oy <= 0) continue;
                    count++;
                    if (ox < oy) {
                        double s = (dx == 0 ? (a < b ? -1 : 1) : -Math.signum(dx)) * ox / 2.0;
                        cx[a] += s; cx[b] -= s;
                    } else {
                        double s = (dy == 0 ? (a < b ? -1 : 1) : -Math.signum(dy)) * oy / 2.0;
                        cy[a] += s; cy[b] -= s;
                    }
                }
            }
        }
        return count;
    }

    /** После привязки к сетке могли появиться тесные места: раздвигаем целыми шагами по 10px. */
    private static void fixOverlaps(Result r, int[] w, int[] h) {
        int n = w.length;
        for (int iter = 0; iter < 500; iter++) {
            boolean changed = false;
            for (int a = 0; a < n; a++) {
                for (int b = a + 1; b < n; b++) {
                    if (!tooClose(r, w, h, a, b, GAP - 10)) continue;
                    changed = true;
                    int dx = (r.x[b] + w[b] / 2) - (r.x[a] + w[a] / 2);
                    int dy = (r.y[b] + h[b] / 2) - (r.y[a] + h[a] / 2);
                    int ox = (w[a] + w[b]) / 2 + GAP - Math.abs(dx);
                    int oy = (h[a] + h[b]) / 2 + GAP - Math.abs(dy);
                    if (ox < oy) {
                        int s = ((ox + 19) / 20) * 10 * (dx >= 0 ? 1 : -1);
                        r.x[b] += s; r.x[a] -= s;
                    } else {
                        int s = ((oy + 19) / 20) * 10 * (dy >= 0 ? 1 : -1);
                        r.y[b] += s; r.y[a] -= s;
                    }
                }
            }
            if (!changed) break;
        }
    }

    private static boolean tooClose(Result r, int[] w, int[] h, int a, int b, int gap) {
        return r.x[a] < r.x[b] + w[b] + gap && r.x[b] < r.x[a] + w[a] + gap
                && r.y[a] < r.y[b] + h[b] + gap && r.y[b] < r.y[a] + h[a] + gap;
    }

    /** Сдвигает блоки к точке притяжения по каждой оси шагами по 10px, пока не упрутся в соседей. */
    private static void squeeze(Result r, int[] w, int[] h, Anchor anchor) {
        int n = w.length;
        for (int pass = 0; pass < 200; pass++) {
            boolean moved = false;
            double[] cx = new double[n], cy = new double[n];
            for (int i = 0; i < n; i++) { cx[i] = r.x[i] + w[i] / 2.0; cy[i] = r.y[i] + h[i] / 2.0; }
            double[] a = anchorPoint(cx, cy, anchor);
            for (int i = 0; i < n; i++) {
                int sx = (int) Math.signum(a[0] - (r.x[i] + w[i] / 2.0)) * 10;
                int sy = (int) Math.signum(a[1] - (r.y[i] + h[i] / 2.0)) * 10;
                if (sx != 0 && canMove(r, w, h, i, sx, 0)) { r.x[i] += sx; moved = true; }
                if (sy != 0 && canMove(r, w, h, i, 0, sy)) { r.y[i] += sy; moved = true; }
            }
            if (!moved) break;
        }
    }

    private static boolean canMove(Result r, int[] w, int[] h, int i, int dx, int dy) {
        r.x[i] += dx; r.y[i] += dy;
        boolean ok = true;
        for (int j = 0; j < w.length && ok; j++) {
            if (j != i && tooClose(r, w, h, i, j, GAP - 10)) ok = false;
        }
        r.x[i] -= dx; r.y[i] -= dy;
        return ok;
    }

    private static void normalize(Result r, int[] w, int[] h) {
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE;
        for (int i = 0; i < w.length; i++) { minX = Math.min(minX, r.x[i]); minY = Math.min(minY, r.y[i]); }
        for (int i = 0; i < w.length; i++) { r.x[i] += ORIGIN - minX; r.y[i] += ORIGIN - minY; }
    }

    private static int snap10(double v) {
        return (int) (Math.round(v / 10.0) * 10);
    }
}
