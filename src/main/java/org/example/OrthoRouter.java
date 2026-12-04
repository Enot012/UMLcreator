package org.example;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;

/**
 * Ортогональная трассировка связей на сетке 10px с обходом блоков (алгоритм Дейкстры по состояниям
 * «узел сетки + направление»).
 * <ul>
 *   <li>Вокруг каждого блока — запретная зона шириной {@link #MARGIN}: линии идут рядом, но не пересекают блок.</li>
 *   <li>Линия выходит из блока и входит в блок по оси его центра (umlfri2 сам обрезает отрезок
 *       «центр → первая/последняя точка» по границе блока), поэтому порты стоят на осях центров.</li>
 *   <li>Штрафы за повороты, за совпадение с чужими линиями и за пересечения распределяют линии по
 *       параллельным дорожкам; связи с общим концом (например, несколько наследников одного родителя)
 *       могут сливаться.</li>
 *   <li>Для наследования предпочтителен выход сверху потомка и вход снизу родителя.</li>
 * </ul>
 */
final class OrthoRouter {

    static final int STEP = 10;
    static final int MARGIN = 20;
    private static final int TURN = 40;
    private static final int OVERLAP = 30;
    private static final int CROSS = 25;
    private static final int[] DX = {0, 1, 0, -1};
    private static final int[] DY = {-1, 0, 1, 0};

    private final int[][] boxes; // {x, y, w, h}
    private final int gw, gh;
    private final boolean[] blocked;
    private final int[] hUse, vUse; // последний маршрут, занявший ребро вправо / вниз от узла
    private final List<int[]> edges;

    private OrthoRouter(int[][] boxes, List<int[]> edges) {
        this.boxes = boxes;
        this.edges = edges;
        int maxX = 0, maxY = 0;
        for (int[] b : boxes) {
            maxX = Math.max(maxX, b[0] + b[2]);
            maxY = Math.max(maxY, b[1] + b[3]);
        }
        gw = (maxX + 200) / STEP + 1;
        gh = (maxY + 200) / STEP + 1;
        blocked = new boolean[gw * gh];
        hUse = new int[gw * gh];
        vUse = new int[gw * gh];
        Arrays.fill(hUse, -1);
        Arrays.fill(vUse, -1);
        for (int[] b : boxes) {
            int x0 = b[0] - MARGIN, x1 = b[0] + b[2] + MARGIN;
            int y0 = b[1] - MARGIN, y1 = b[1] + b[3] + MARGIN;
            for (int iy = Math.max(0, y0 / STEP); iy <= Math.min(gh - 1, y1 / STEP); iy++) {
                int py = iy * STEP;
                if (py <= y0 || py >= y1) continue;
                for (int ix = Math.max(0, x0 / STEP); ix <= Math.min(gw - 1, x1 / STEP); ix++) {
                    int px = ix * STEP;
                    if (px > x0 && px < x1) blocked[iy * gw + ix] = true;
                }
            }
        }
    }

    /**
     * Трассирует связи.
     *
     * @param boxes блоки {x, y, w, h}; x, y, w, h кратны 10, центры тоже на сетке
     * @param edges связи {источник, назначение} — индексы блоков
     * @param priority true — трассировать раньше остальных (наследование)
     * @return для каждой связи список промежуточных точек {x, y} (без центров блоков); пустой — прямая линия
     */
    static List<List<int[]>> route(int[][] boxes, List<int[]> edges, boolean[] priority) {
        OrthoRouter r = new OrthoRouter(boxes, edges);
        List<List<int[]>> result = new ArrayList<>();
        for (int i = 0; i < edges.size(); i++) result.add(new ArrayList<>());

        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < edges.size(); i++) order.add(i);
        order.sort(Comparator.<Integer>comparingInt(i -> priority[i] ? 0 : 1)
                .thenComparingInt(i -> r.distance(edges.get(i))));
        for (int i : order) result.set(i, r.routeOne(i));
        return result;
    }

    private int distance(int[] e) {
        int[] a = boxes[e[0]], b = boxes[e[1]];
        return Math.abs(a[0] + a[2] / 2 - b[0] - b[2] / 2) + Math.abs(a[1] + a[3] / 2 - b[1] - b[3] / 2);
    }

    /** Порт блока на стороне s (0 верх, 1 право, 2 низ, 3 лево): {x, y}. */
    private int[] port(int[] b, int s) {
        return switch (s) {
            case 0 -> new int[]{b[0] + b[2] / 2, b[1] - MARGIN};
            case 1 -> new int[]{b[0] + b[2] + MARGIN, b[1] + b[3] / 2};
            case 2 -> new int[]{b[0] + b[2] / 2, b[1] + b[3] + MARGIN};
            default -> new int[]{b[0] - MARGIN, b[1] + b[3] / 2};
        };
    }

    /** Штраф за использование стороны s как порта, в зависимости от предпочтительной стороны. */
    private static int sidePenalty(int s, int preferred) {
        if (s == preferred) return 0;
        if (Math.abs(s - preferred) == 2) return 250;
        return 80;
    }

    private boolean related(int a, int b) {
        int[] x = edges.get(a), y = edges.get(b);
        return x[0] == y[0] || x[1] == y[1] || x[0] == y[1] || x[1] == y[0];
    }

    private List<int[]> routeOne(int id) {
        int[] e = edges.get(id);
        int[] src = boxes[e[0]], dst = boxes[e[1]];

        int srcPref, dstPref;
        if (dst[1] + dst[3] <= src[1]) { srcPref = 0; dstPref = 2; }          // цель выше
        else if (dst[1] >= src[1] + src[3]) { srcPref = 2; dstPref = 0; }     // цель ниже
        else if (dst[0] > src[0]) { srcPref = 1; dstPref = 3; }                // в одной строке, справа
        else { srcPref = 3; dstPref = 1; }

        int n = gw * gh;
        int[] dist = new int[n * 4];
        int[] prev = new int[n * 4];
        Arrays.fill(dist, Integer.MAX_VALUE);
        Arrays.fill(prev, -1);
        PriorityQueue<Long> pq = new PriorityQueue<>();

        for (int s = 0; s < 4; s++) {
            int[] p = port(src, s);
            int node = nodeAt(p[0], p[1]);
            if (node < 0 || blocked[node]) continue;
            int st = node * 4 + s;
            dist[st] = sidePenalty(s, srcPref);
            pq.add(((long) dist[st] << 32) | st);
        }
        int[] goalNode = new int[4];
        for (int s = 0; s < 4; s++) {
            int[] p = port(dst, s);
            int node = nodeAt(p[0], p[1]);
            goalNode[s] = node >= 0 && !blocked[node] ? node : -1;
        }

        long best = Long.MAX_VALUE;
        int bestState = -1;
        while (!pq.isEmpty()) {
            long top = pq.poll();
            int cost = (int) (top >>> 32);
            int st = (int) top;
            if (cost > dist[st]) continue;
            if (cost >= best) break;
            int node = st / 4, dir = st % 4;

            for (int s = 0; s < 4; s++) {
                if (goalNode[s] == node) {
                    long total = cost + sidePenalty(s, dstPref) + (dir != (s + 2) % 4 ? TURN : 0);
                    if (total < best) { best = total; bestState = st; }
                }
            }

            int nx = node % gw, ny = node / gw;
            for (int turn = -1; turn <= 1; turn++) {
                int nd = (dir + turn + 4) % 4;
                int tx = nx + DX[nd], ty = ny + DY[nd];
                if (tx < 0 || ty < 0 || tx >= gw || ty >= gh) continue;
                int target = ty * gw + tx;
                if (blocked[target]) continue;
                int step = STEP + (turn != 0 ? TURN : 0) + congestion(id, node, target, nd);
                int ns = target * 4 + nd;
                if (cost + step < dist[ns]) {
                    dist[ns] = cost + step;
                    prev[ns] = st;
                    pq.add(((long) dist[ns] << 32) | ns);
                }
            }
        }
        if (bestState < 0) return new ArrayList<>(); // путь не найден — прямая линия

        List<int[]> path = new ArrayList<>();
        for (int st = bestState; st >= 0; st = prev[st]) {
            int node = st / 4;
            path.add(new int[]{(node % gw) * STEP, (node / gw) * STEP});
            if (prev[st] >= 0) markUsed(id, prev[st] / 4, node);
        }
        java.util.Collections.reverse(path);
        return corners(path, new int[]{src[0] + src[2] / 2, src[1] + src[3] / 2},
                new int[]{dst[0] + dst[2] / 2, dst[1] + dst[3] / 2});
    }

    private int congestion(int id, int from, int to, int dir) {
        boolean horizontal = dir == 1 || dir == 3;
        int key = Math.min(from, to);
        int use = horizontal ? hUse[key] : vUse[key];
        int c = 0;
        if (use >= 0 && use != id && !related(use, id)) c += OVERLAP;
        // пересечение с перпендикулярной линией, проходящей через целевой узел
        int p1, p2;
        if (horizontal) {
            p1 = vUse[to];
            p2 = to - gw >= 0 ? vUse[to - gw] : -1;
        } else {
            p1 = hUse[to];
            p2 = to - 1 >= 0 ? hUse[to - 1] : -1;
        }
        if (p1 >= 0 && p1 == p2 && p1 != id && !related(p1, id)) c += CROSS;
        return c;
    }

    private void markUsed(int id, int a, int b) {
        int key = Math.min(a, b);
        if (Math.abs(a - b) == 1) hUse[key] = id; else vUse[key] = id;
    }

    private int nodeAt(int x, int y) {
        if (x < 0 || y < 0 || x % STEP != 0 || y % STEP != 0) return -1;
        int ix = x / STEP, iy = y / STEP;
        return ix < gw && iy < gh ? iy * gw + ix : -1;
    }

    /**
     * Оставляет только точки поворота. К пути с обоих концов добавляются центры блоков (из них umlfri2
     * рисует первый/последний отрезок), поэтому порт сохраняется, если путь не продолжает ось центра.
     */
    private static List<int[]> corners(List<int[]> path, int[] from, int[] to) {
        List<int[]> full = new ArrayList<>();
        full.add(from);
        full.addAll(path);
        full.add(to);
        List<int[]> r = new ArrayList<>();
        for (int i = 1; i + 1 < full.size(); i++) {
            int[] a = full.get(i - 1), b = full.get(i), c = full.get(i + 1);
            boolean collinear = (a[0] == b[0] && b[0] == c[0]) || (a[1] == b[1] && b[1] == c[1]);
            if (!collinear) r.add(b);
        }
        return r;
    }
}
