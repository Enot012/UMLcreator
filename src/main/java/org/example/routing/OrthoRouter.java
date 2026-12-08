package org.example.routing;

import org.example.constants.Side;
import org.example.geometry.Link;
import org.example.geometry.Point;
import org.example.geometry.Rect;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;

import static org.example.constants.RoutingConstants.*;

/**
 * Ортогональная трассировка связей на сетке {@code STEP} px с обходом блоков (алгоритм Дейкстры по состояниям
 * «узел сетки + направление») и перепрокладкой линий.
 * <ul>
 *   <li>Вокруг каждого блока — запретная зона шириной {@code MARGIN}: линии идут рядом, но не пересекают блок.</li>
 *   <li>На каждой стороне блока несколько портов (шаг {@code PORT_STEP} px от оси центра); порт занимает
 *       только одна линия, поэтому линии выходят и входят в разных местах. umlfri2 обрезает первый и
 *       последний отрезок по границе блока как луч «центр → точка порта», так что короткий вход в блок у
 *       смещённого порта чуть наклонён — на несколько пикселей.</li>
 *   <li>Совпадение линий на общей дорожке запрещено (если путь иначе не находится — допускается со штрафом);
 *       пересекаться линии могут, штраф за пересечение минимизирует их число.</li>
 *   <li>Сначала линии прокладываются по очереди, затем каждая линия по очереди стирается и прокладывается
 *       заново с учётом всех остальных ({@code ROUNDS} проходов) — это убирает последствия «жадного»
 *       порядка: пересечения и наложения.</li>
 *   <li>Для наследования предпочтителен выход сверху потомка и вход снизу родителя.</li>
 * </ul>
 */
public final class OrthoRouter implements EdgeRouter {

    @Override
    public List<List<Point>> route(List<Rect> boxes, List<Link> links, List<Boolean> priority) {
        Run run = new Run(boxes, links);

        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < links.size(); i++) order.add(i);
        order.sort(Comparator.<Integer>comparingInt(i -> priority.get(i) ? 0 : 1)
                .thenComparingInt(run::distance));

        for (int i : order) run.routeOne(i);
        for (int round = 0; round < ROUNDS; round++) {
            for (int i : order) {
                run.unmark(i);
                run.routeOne(i);
            }
        }

        List<List<Point>> result = new ArrayList<>();
        for (int i = 0; i < links.size(); i++) result.add(run.toPoints(i));
        return result;
    }

    /** Состояние одной трассировки: сетка, занятость дорожек и портов, найденные маршруты. */
    private static final class Run {
        private final List<Rect> boxes;
        private final List<Link> links;
        private final int gw, gh;
        private final boolean[] blocked;
        private final int[] hUse, vUse; // последняя связь, занявшая ребро вправо / вниз от узла
        private final int[][] paths;    // узлы сетки текущего маршрута каждой связи
        private final int[] portOwner;  // кто занимает узел-порт (-1 свободен)
        private final int[] goalInfo, goalStamp; // порты цели текущего поиска: (штраф << 3) | сторона
        private boolean strict;

        // рабочие массивы Дейкстры; stamp позволяет не очищать их между запусками
        private final int[] dist, prev, stamp;
        private int stampCounter;

        Run(List<Rect> boxes, List<Link> links) {
            this.boxes = boxes;
            this.links = links;
            int maxX = 0, maxY = 0;
            for (Rect b : boxes) {
                maxX = Math.max(maxX, b.x() + b.width());
                maxY = Math.max(maxY, b.y() + b.height());
            }
            gw = (maxX + GRID_PADDING) / STEP + 1;
            gh = (maxY + GRID_PADDING) / STEP + 1;
            int n = gw * gh;
            blocked = new boolean[n];
            hUse = new int[n];
            vUse = new int[n];
            Arrays.fill(hUse, -1);
            Arrays.fill(vUse, -1);
            dist = new int[n * SIDES];
            prev = new int[n * SIDES];
            stamp = new int[n * SIDES];
            paths = new int[links.size()][];
            portOwner = new int[n];
            Arrays.fill(portOwner, -1);
            goalInfo = new int[n];
            goalStamp = new int[n];
            for (Rect b : boxes) blockMargin(b);
        }

        /** Помечает занятыми узлы сетки внутри блока и его запретной зоны. */
        private void blockMargin(Rect b) {
            int x0 = b.x() - MARGIN, x1 = b.x() + b.width() + MARGIN;
            int y0 = b.y() - MARGIN, y1 = b.y() + b.height() + MARGIN;
            for (int iy = Math.max(0, y0 / STEP); iy <= Math.min(gh - 1, y1 / STEP); iy++) {
                int py = iy * STEP;
                if (py <= y0 || py >= y1) continue;
                for (int ix = Math.max(0, x0 / STEP); ix <= Math.min(gw - 1, x1 / STEP); ix++) {
                    int px = ix * STEP;
                    if (px > x0 && px < x1) blocked[iy * gw + ix] = true;
                }
            }
        }

        int distance(int linkIndex) {
            Rect a = boxes.get(links.get(linkIndex).from()), b = boxes.get(links.get(linkIndex).to());
            return Math.abs(a.centerX() - b.centerX()) + Math.abs(a.centerY() - b.centerY());
        }

        /** Максимальный номер порта (в обе стороны от оси центра) на стороне s блока b. */
        private static int maxSlot(Rect b, Side s) {
            int length = s.isHorizontal() ? b.height() : b.width();
            return Math.max(0, Math.min(MAX_PORTS, (length / 2 - MARGIN) / PORT_STEP));
        }

        /** Порт номер k блока на стороне s: точка на расстоянии MARGIN от блока, смещённая на k шагов от оси. */
        private static Point port(Rect b, Side s, int k) {
            int off = k * PORT_STEP;
            return switch (s) {
                case TOP -> new Point(b.x() + b.width() / 2 + off, b.y() - MARGIN);
                case RIGHT -> new Point(b.x() + b.width() + MARGIN, b.y() + b.height() / 2 + off);
                case BOTTOM -> new Point(b.x() + b.width() / 2 + off, b.y() + b.height() + MARGIN);
                case LEFT -> new Point(b.x() - MARGIN, b.y() + b.height() / 2 + off);
            };
        }

        /** Штраф за использование стороны s как порта, в зависимости от предпочтительной стороны. */
        private static int sidePenalty(Side s, Side preferred) {
            if (s == preferred) return 0;
            if (s == preferred.opposite()) return SIDE_OPPOSITE_COST;
            return SIDE_ADJACENT_COST;
        }

        private boolean related(int a, int b) {
            Link x = links.get(a), y = links.get(b);
            return x.from() == y.from() || x.to() == y.to() || x.from() == y.to() || x.to() == y.from();
        }

        void routeOne(int id) {
            strict = true;
            if (!attempt(id)) {
                strict = false;
                if (!attempt(id)) paths[id] = new int[0]; // путь не найден — прямая линия
            }
        }

        private boolean attempt(int id) {
            Link link = links.get(id);
            Rect src = boxes.get(link.from()), dst = boxes.get(link.to());

            Side srcPref, dstPref;
            if (dst.y() + dst.height() <= src.y()) { srcPref = Side.TOP; dstPref = Side.BOTTOM; }          // цель выше
            else if (dst.y() >= src.y() + src.height()) { srcPref = Side.BOTTOM; dstPref = Side.TOP; }      // цель ниже
            else if (dst.x() > src.x()) { srcPref = Side.RIGHT; dstPref = Side.LEFT; }                      // в одной строке, справа
            else { srcPref = Side.LEFT; dstPref = Side.RIGHT; }

            stampCounter++;
            PriorityQueue<Long> pq = new PriorityQueue<>();

            for (Side s : Side.values()) {
                int m = maxSlot(src, s);
                for (int k = -m; k <= m; k++) {
                    int node = portNode(port(src, s, k), id);
                    if (node < 0) continue;
                    int st = node * SIDES + s.index();
                    set(st, sidePenalty(s, srcPref) + PORT_OFFSET_COST * Math.abs(k), -1);
                    pq.add(((long) dist[st] << 32) | st);
                }
            }
            for (Side s : Side.values()) {
                int m = maxSlot(dst, s);
                for (int k = -m; k <= m; k++) {
                    int node = portNode(port(dst, s, k), id);
                    if (node < 0) continue;
                    goalStamp[node] = stampCounter;
                    goalInfo[node] = ((sidePenalty(s, dstPref) + PORT_OFFSET_COST * Math.abs(k)) << 3) | s.index();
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
                int node = st / SIDES, dir = st % SIDES;

                if (goalStamp[node] == stampCounter) {
                    int side = goalInfo[node] & 7, penalty = goalInfo[node] >> 3;
                    long total = cost + penalty + (dir != Side.of(side).opposite().index() ? TURN_COST : 0);
                    if (total < best) { best = total; bestState = st; }
                }

                int nx = node % gw, ny = node / gw;
                for (int turn = -1; turn <= 1; turn++) {
                    Side nd = Side.of(dir + turn);
                    int tx = nx + nd.dx(), ty = ny + nd.dy();
                    if (tx < 0 || ty < 0 || tx >= gw || ty >= gh) continue;
                    int target = ty * gw + tx;
                    if (blocked[target] || (portOwner[target] >= 0 && portOwner[target] != id)) continue;
                    int c = congestion(id, node, target, nd);
                    if (c < 0) continue;
                    int step = STEP + (turn != 0 ? TURN_COST : 0) + c;
                    int ns = target * SIDES + nd.index();
                    if (stamp[ns] != stampCounter || cost + step < dist[ns]) {
                        set(ns, cost + step, st);
                        pq.add(((long) dist[ns] << 32) | ns);
                    }
                }
            }
            if (bestState < 0) return false;

            List<Integer> nodes = new ArrayList<>();
            for (int st = bestState; st >= 0; st = prev[st]) nodes.add(st / SIDES);
            Collections.reverse(nodes);
            paths[id] = nodes.stream().mapToInt(Integer::intValue).toArray();
            for (int i = 1; i < paths[id].length; i++) markUsed(id, paths[id][i - 1], paths[id][i]);
            portOwner[paths[id][0]] = id;
            portOwner[paths[id][paths[id].length - 1]] = id;
            return true;
        }

        /** Узел сетки порта, если он свободен для связи id; иначе -1. */
        private int portNode(Point p, int id) {
            int node = nodeAt(p.x(), p.y());
            if (node < 0 || blocked[node] || (portOwner[node] >= 0 && portOwner[node] != id)) return -1;
            return node;
        }

        private void set(int state, int d, int p) {
            stamp[state] = stampCounter;
            dist[state] = d;
            prev[state] = p;
        }

        /** Стирает занятость сетки маршрутом связи (только записи, которые ещё принадлежат ей). */
        void unmark(int id) {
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

        /** Дополнительная стоимость шага from→to; -1 — шаг запрещён (дорожка занята в строгом режиме). */
        private int congestion(int id, int from, int to, Side dir) {
            boolean horizontal = dir.isHorizontal();
            int key = Math.min(from, to);
            int use = horizontal ? hUse[key] : vUse[key];
            int c = 0;
            if (use >= 0 && use != id) {
                if (strict) return -1;
                c += OVERLAP_COST;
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
            if (p1 >= 0 && p1 == p2 && p1 != id && !related(p1, id)) c += CROSS_COST;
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
        List<Point> toPoints(int id) {
            Rect src = boxes.get(links.get(id).from()), dst = boxes.get(links.get(id).to());
            List<Point> full = new ArrayList<>();
            full.add(new Point(src.centerX(), src.centerY()));
            for (int node : paths[id]) full.add(new Point((node % gw) * STEP, (node / gw) * STEP));
            full.add(new Point(dst.centerX(), dst.centerY()));
            List<Point> r = new ArrayList<>();
            for (int i = 1; i + 1 < full.size(); i++) {
                Point a = full.get(i - 1), b = full.get(i), c = full.get(i + 1);
                boolean collinear = (a.x() == b.x() && b.x() == c.x()) || (a.y() == b.y() && b.y() == c.y());
                if (!collinear) r.add(b);
            }
            return r;
        }
    }

    private static final int SIDES = Side.values().length;
}
