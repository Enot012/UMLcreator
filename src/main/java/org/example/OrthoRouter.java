package org.example;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;

/**
 * Ортогональная трассировка связей на сетке 5px с обходом блоков (алгоритм Дейкстры по состояниям
 * «узел сетки + направление») и перепрокладкой линий.
 * <ul>
 *   <li>Вокруг каждого блока — запретная зона шириной {@link #MARGIN}: линии идут рядом, но не пересекают блок.</li>
 *   <li>На каждой стороне блока несколько портов (шаг {@link #PORT_STEP} px от оси центра); порт занимает
 *       только одна линия, поэтому линии выходят и входят в разных местах. umlfri2 обрезает первый и
 *       последний отрезок по границе блока как луч «центр → точка порта», так что короткий вход в блок у
 *       смещённого порта чуть наклонён — на несколько пикселей.</li>
 *   <li>Совпадение линий на общей дорожке запрещено (если путь иначе не находится — допускается со штрафом);
 *       пересекаться линии могут, штраф за пересечение минимизирует их число.</li>
 *   <li>Сначала линии прокладываются по очереди, затем каждая линия по очереди стирается и прокладывается
 *       заново с учётом всех остальных ({@link #ROUNDS} проходов) — это убирает последствия «жадного»
 *       порядка: пересечения и наложения.</li>
 *   <li>Для наследования предпочтителен выход сверху потомка и вход снизу родителя.</li>
 * </ul>
 */
final class OrthoRouter {

    /** Шаг сетки = расстояние между параллельными линиями. */
    static final int STEP = 10;
    static final int MARGIN = 20;
    /** Расстояние между соседними портами на стороне блока. */
    static final int PORT_STEP = 10;
    private static final int MAX_PORTS = 5; // портов в каждую сторону от оси центра
    private static final int ROUNDS = 3;
    private static final int TURN = 40;
    private static final int OVERLAP = 60;   // за шаг по занятой дорожке (только если строго не получилось)
    private static final int CROSS = 80;     // за пересечение чужой линии
    private static final int[] DX = {0, 1, 0, -1};
    private static final int[] DY = {-1, 0, 1, 0};

    private final int[][] boxes; // {x, y, w, h}
    private final int gw, gh;
    private final boolean[] blocked;
    private final int[] hUse, vUse; // последний маршрут, занявший ребро вправо / вниз от узла
    private final List<int[]> edges;
    private final int[][] paths;    // узлы сетки текущего маршрута каждой связи
    private final int[] portOwner;  // кто занимает узел-порт (-1 свободен)
    private final int[] goalInfo, goalStamp; // порты цели текущего поиска: (штраф << 3) | сторона
    private boolean strict;

    // рабочие массивы Дейкстры; stamp позволяет не очищать их между запусками
    private final int[] dist, prev, stamp;
    private int stampCounter;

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
        int n = gw * gh;
        blocked = new boolean[n];
        hUse = new int[n];
        vUse = new int[n];
        Arrays.fill(hUse, -1);
        Arrays.fill(vUse, -1);
        dist = new int[n * 4];
        prev = new int[n * 4];
        stamp = new int[n * 4];
        paths = new int[edges.size()][];
        portOwner = new int[n];
        Arrays.fill(portOwner, -1);
        goalInfo = new int[n];
        goalStamp = new int[n];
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

        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < edges.size(); i++) order.add(i);
        order.sort(Comparator.<Integer>comparingInt(i -> priority[i] ? 0 : 1)
                .thenComparingInt(i -> r.distance(edges.get(i))));

        for (int i : order) r.routeOne(i);
        for (int round = 0; round < ROUNDS; round++) {
            for (int i : order) {
                r.unmark(i);
                r.routeOne(i);
            }
        }

        List<List<int[]>> result = new ArrayList<>();
        for (int i = 0; i < edges.size(); i++) result.add(r.toPoints(i));
        return result;
    }

    private int distance(int[] e) {
        int[] a = boxes[e[0]], b = boxes[e[1]];
        return Math.abs(a[0] + a[2] / 2 - b[0] - b[2] / 2) + Math.abs(a[1] + a[3] / 2 - b[1] - b[3] / 2);
    }

    /** Максимальный номер порта (в обе стороны от оси центра) на стороне s блока b. */
    private static int maxSlot(int[] b, int s) {
        int length = (s == 0 || s == 2) ? b[2] : b[3];
        return Math.max(0, Math.min(MAX_PORTS, (length / 2 - MARGIN) / PORT_STEP));
    }

    /** Порт k блока на стороне s (0 верх, 1 право, 2 низ, 3 лево): {x, y}. */
    private int[] port(int[] b, int s, int k) {
        int off = k * PORT_STEP;
        return switch (s) {
            case 0 -> new int[]{b[0] + b[2] / 2 + off, b[1] - MARGIN};
            case 1 -> new int[]{b[0] + b[2] + MARGIN, b[1] + b[3] / 2 + off};
            case 2 -> new int[]{b[0] + b[2] / 2 + off, b[1] + b[3] + MARGIN};
            default -> new int[]{b[0] - MARGIN, b[1] + b[3] / 2 + off};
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

    private void routeOne(int id) {
        strict = true;
        if (!attempt(id)) {
            strict = false;
            if (!attempt(id)) paths[id] = new int[0]; // путь не найден — прямая линия
        }
    }

    private boolean attempt(int id) {
        int[] e = edges.get(id);
        int[] src = boxes[e[0]], dst = boxes[e[1]];

        int srcPref, dstPref;
        if (dst[1] + dst[3] <= src[1]) { srcPref = 0; dstPref = 2; }          // цель выше
        else if (dst[1] >= src[1] + src[3]) { srcPref = 2; dstPref = 0; }     // цель ниже
        else if (dst[0] > src[0]) { srcPref = 1; dstPref = 3; }                // в одной строке, справа
        else { srcPref = 3; dstPref = 1; }

        stampCounter++;
        PriorityQueue<Long> pq = new PriorityQueue<>();

        for (int s = 0; s < 4; s++) {
            int m = maxSlot(src, s);
            for (int k = -m; k <= m; k++) {
                int[] p = port(src, s, k);
                int node = nodeAt(p[0], p[1]);
                if (node < 0 || blocked[node] || (portOwner[node] >= 0 && portOwner[node] != id)) continue;
                int st = node * 4 + s;
                set(st, sidePenalty(s, srcPref) + 3 * Math.abs(k), -1);
                pq.add(((long) dist[st] << 32) | st);
            }
        }
        for (int s = 0; s < 4; s++) {
            int m = maxSlot(dst, s);
            for (int k = -m; k <= m; k++) {
                int[] p = port(dst, s, k);
                int node = nodeAt(p[0], p[1]);
                if (node < 0 || blocked[node] || (portOwner[node] >= 0 && portOwner[node] != id)) continue;
                goalStamp[node] = stampCounter;
                goalInfo[node] = ((sidePenalty(s, dstPref) + 3 * Math.abs(k)) << 3) | s;
            }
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

            if (goalStamp[node] == stampCounter) {
                int side = goalInfo[node] & 7, penalty = goalInfo[node] >> 3;
                long total = cost + penalty + (dir != (side + 2) % 4 ? TURN : 0);
                if (total < best) { best = total; bestState = st; }
            }

            int nx = node % gw, ny = node / gw;
            for (int turn = -1; turn <= 1; turn++) {
                int nd = (dir + turn + 4) % 4;
                int tx = nx + DX[nd], ty = ny + DY[nd];
                if (tx < 0 || ty < 0 || tx >= gw || ty >= gh) continue;
                int target = ty * gw + tx;
                if (blocked[target] || (portOwner[target] >= 0 && portOwner[target] != id)) continue;
                int c = congestion(id, node, target, nd);
                if (c < 0) continue;
                int step = STEP + (turn != 0 ? TURN : 0) + c;
                int ns = target * 4 + nd;
                if (stamp[ns] != stampCounter || cost + step < dist[ns]) {
                    set(ns, cost + step, st);
                    pq.add(((long) dist[ns] << 32) | ns);
                }
            }
        }
        if (bestState < 0) return false;

        List<Integer> nodes = new ArrayList<>();
        for (int st = bestState; st >= 0; st = prev[st]) nodes.add(st / 4);
        java.util.Collections.reverse(nodes);
        paths[id] = nodes.stream().mapToInt(Integer::intValue).toArray();
        for (int i = 1; i < paths[id].length; i++) markUsed(id, paths[id][i - 1], paths[id][i]);
        portOwner[paths[id][0]] = id;
        portOwner[paths[id][paths[id].length - 1]] = id;
        return true;
    }

    private void set(int state, int d, int p) {
        stamp[state] = stampCounter;
        dist[state] = d;
        prev[state] = p;
    }

    /** Стирает занятость сетки маршрутом связи (только записи, которые ещё принадлежат ей). */
    private void unmark(int id) {
        int[] p = paths[id];
        if (p == null) return;
        if (p.length > 0) {
            if (portOwner[p[0]] == id) portOwner[p[0]] = -1;
            if (portOwner[p[p.length - 1]] == id) portOwner[p[p.length - 1]] = -1;
        }
        for (int i = 1; i < p.length; i++) {
            int key = Math.min(p[i - 1], p[i]);
            if (Math.abs(p[i - 1] - p[i]) == 1) { if (hUse[key] == id) hUse[key] = -1; }
            else if (vUse[key] == id) vUse[key] = -1;
        }
        paths[id] = null;
    }

    private int congestion(int id, int from, int to, int dir) {
        boolean horizontal = dir == 1 || dir == 3;
        int key = Math.min(from, to);
        int use = horizontal ? hUse[key] : vUse[key];
        int c = 0;
        if (use >= 0 && use != id) {
            if (strict) return -1;
            c += OVERLAP;
        }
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
    private List<int[]> toPoints(int id) {
        int[] e = edges.get(id);
        int[] src = boxes[e[0]], dst = boxes[e[1]];
        List<int[]> full = new ArrayList<>();
        full.add(new int[]{src[0] + src[2] / 2, src[1] + src[3] / 2});
        for (int node : paths[id]) full.add(new int[]{(node % gw) * STEP, (node / gw) * STEP});
        full.add(new int[]{dst[0] + dst[2] / 2, dst[1] + dst[3] / 2});
        List<int[]> r = new ArrayList<>();
        for (int i = 1; i + 1 < full.size(); i++) {
            int[] a = full.get(i - 1), b = full.get(i), c = full.get(i + 1);
            boolean collinear = (a[0] == b[0] && b[0] == c[0]) || (a[1] == b[1] && b[1] == c[1]);
            if (!collinear) r.add(b);
        }
        return r;
    }
}
