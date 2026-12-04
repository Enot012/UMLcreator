package org.example;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/**
 * Послойная раскладка графа классов: «верхние» узлы — родители/пользователи, «нижние» — потомки/используемые.
 * <ol>
 *   <li>Рёбра «a выше b» добавляются в DAG по приоритету (сначала наследование/реализация, потом зависимости
 *       по убыванию веса), ребро, замыкающее цикл, отбрасывается.</li>
 *   <li>Слой узла — длина самого длинного пути сверху; «истоки» подтягиваются к своим потомкам.</li>
 *   <li>Порядок внутри слоя подбирается барицентрической эвристикой (меньше пересечений).</li>
 *   <li>Широкие слои разбиваются на несколько строк, строки выравниваются по соседям.</li>
 * </ol>
 * Размеры должны быть кратны 20, а результат — координаты, кратные 10 (центры блоков тоже на сетке 10).
 */
final class LayeredLayout {

    static final int GAP_X = 60;
    static final int GAP_Y = 100;
    static final int ORIGIN_X = 120;
    static final int ORIGIN_Y = 120;

    /** Результат: левый верхний угол каждого блока. */
    static final class Result {
        final int[] x, y;
        Result(int n) { x = new int[n]; y = new int[n]; }
    }

    /**
     * @param w          ширины блоков (кратны 20)
     * @param h          высоты блоков (кратны 20)
     * @param hier       рёбра иерархии {родитель, потомок}: родитель размещается выше
     * @param usage      рёбра зависимостей {кто, от кого, вес}: «кто» размещается выше
     */
    static Result layout(int[] w, int[] h, List<int[]> hier, List<int[]> usage) {
        int n = w.length;
        Result res = new Result(n);
        if (n == 0) return res;

        // зависимости между «братьями» (общий родитель) не должны разносить их по разным слоям
        List<int[]> filtered = new ArrayList<>();
        for (int[] e : usage) {
            boolean siblings = false;
            for (int[] p : hier) {
                if (p[1] != e[0]) continue;
                for (int[] q : hier) if (q[0] == p[0] && q[1] == e[1]) siblings = true;
            }
            if (!siblings) filtered.add(e);
        }
        usage = filtered;

        // --- 1-2. DAG и слои: слабые зависимости отбрасываются, пока глубина не станет разумной ---
        List<List<Integer>> down = new ArrayList<>();
        List<List<Integer>> up = new ArrayList<>();
        int[] layer = new int[n];
        int maxDepth = Math.max(4, (int) Math.ceil(Math.sqrt(n) * 1.3));
        List<Integer> thresholds = new ArrayList<>();
        thresholds.add(0);
        usage.stream().map(e -> e[2]).distinct().sorted().forEach(thresholds::add);
        thresholds.add(Integer.MAX_VALUE);
        for (int threshold : thresholds) {
            List<int[]> kept = new ArrayList<>();
            for (int[] e : usage) if (e[2] >= threshold) kept.add(e);
            down.clear();
            up.clear();
            buildDag(n, hier, kept, down, up);
            assignLayers(n, down, up, layer);
            if (Arrays.stream(layer).max().getAsInt() + 1 <= maxDepth) break;
        }
        int layers = Arrays.stream(layer).max().getAsInt() + 1;

        // --- 3. порядок внутри слоя ---
        List<List<Integer>> rowsOfLayer = new ArrayList<>();
        for (int l = 0; l < layers; l++) rowsOfLayer.add(new ArrayList<>());
        for (int i = 0; i < n; i++) rowsOfLayer.get(layer[i]).add(i);

        List<List<Integer>> neighbours = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            List<Integer> nb = new ArrayList<>(up.get(i));
            nb.addAll(down.get(i));
            neighbours.add(nb);
        }
        double[] pos = new double[n];
        updatePositions(rowsOfLayer, pos);
        for (int iter = 0; iter < 8; iter++) {
            boolean topDown = iter % 2 == 0;
            for (int k = 0; k < layers; k++) {
                int l = topDown ? k : layers - 1 - k;
                List<Integer> row = rowsOfLayer.get(l);
                double[] bary = new double[n];
                for (int v : row) {
                    double sum = 0; int cnt = 0;
                    for (int nb : neighbours.get(v)) {
                        if (layer[nb] == l) continue;
                        // в сторону уже обработанных слоёв смотрим сильнее, но учитываем всех
                        sum += pos[nb]; cnt++;
                    }
                    bary[v] = cnt == 0 ? pos[v] : sum / cnt;
                }
                row.sort(Comparator.comparingDouble(v -> bary[v]));
                updatePositions(rowsOfLayer, pos);
            }
        }

        // --- 4. строки (разбиение широких слоёв) и координаты ---
        // целевая ширина строки: площадь блоков с зазорами, приведённая к соотношению сторон ~1.6
        double area = 0;
        for (int i = 0; i < n; i++) area += (double) (w[i] + GAP_X) * (h[i] + GAP_Y);
        double maxRowWidth = Math.max(Arrays.stream(w).max().getAsInt() + GAP_X, Math.sqrt(area * 1.6));
        List<List<Integer>> rows = new ArrayList<>();
        for (List<Integer> lr : rowsOfLayer) {
            List<Integer> cur = new ArrayList<>();
            double width = 0;
            for (int v : lr) {
                if (!cur.isEmpty() && width + w[v] + GAP_X > maxRowWidth) {
                    rows.add(cur);
                    cur = new ArrayList<>();
                    width = 0;
                }
                cur.add(v);
                width += w[v] + GAP_X;
            }
            if (!cur.isEmpty()) rows.add(cur);
        }
        int[] rowOf = new int[n];
        for (int r = 0; r < rows.size(); r++) for (int v : rows.get(r)) rowOf[v] = r;

        double[] cx = new double[n];
        for (List<Integer> row : rows) pack(row, w, cx, null);
        for (int iter = 0; iter < 6; iter++) {
            boolean topDown = iter % 2 == 0;
            for (int k = 0; k < rows.size(); k++) {
                int r = topDown ? k : rows.size() - 1 - k;
                List<Integer> row = rows.get(r);
                double[] desired = new double[n];
                for (int v : row) {
                    double sum = 0; int cnt = 0;
                    for (int nb : neighbours.get(v)) {
                        if (rowOf[nb] == r) continue;
                        sum += cx[nb]; cnt++;
                    }
                    desired[v] = cnt == 0 ? cx[v] : sum / cnt;
                }
                pack(row, w, cx, desired);
            }
        }

        double minLeft = Double.MAX_VALUE;
        for (int v = 0; v < n; v++) minLeft = Math.min(minLeft, cx[v] - w[v] / 2.0);
        int y = ORIGIN_Y;
        for (List<Integer> row : rows) {
            int rowH = 0;
            for (int v : row) rowH = Math.max(rowH, h[v]);
            for (int v : row) {
                res.x[v] = snap10(ORIGIN_X + cx[v] - w[v] / 2.0 - minLeft);
                res.y[v] = y + (rowH - h[v]) / 2;
            }
            y += rowH + GAP_Y;
        }
        applyGravity(res, w, h, up);
        return res;
    }

    /**
     * Вертикальное уплотнение: каждый блок поднимается вверх, пока не упрётся в блок выше (с перекрытием
     * по X) или в своего «родителя» по DAG. Убирает пустоту, которую оставляли самые высокие блоки строки.
     */
    private static void applyGravity(Result res, int[] w, int[] h, List<List<Integer>> up) {
        int n = w.length;
        Integer[] order = new Integer[n];
        for (int i = 0; i < n; i++) order[i] = i;
        Arrays.sort(order, Comparator.<Integer>comparingInt(i -> res.y[i]).thenComparingInt(i -> res.x[i]));
        boolean[] placed = new boolean[n];
        for (int v : order) {
            int top = ORIGIN_Y;
            for (int u = 0; u < n; u++) {
                if (!placed[u]) continue;
                boolean overlapX = res.x[v] - GAP_X < res.x[u] + w[u] && res.x[u] - GAP_X < res.x[v] + w[v];
                if (overlapX) top = Math.max(top, res.y[u] + h[u] + GAP_Y);
            }
            for (int u : up.get(v)) {
                if (placed[u]) top = Math.max(top, res.y[u] + h[u] + GAP_Y);
            }
            res.y[v] = Math.min(res.y[v], top);
            placed[v] = true;
        }
    }

    private static void buildDag(int n, List<int[]> hier, List<int[]> usage,
                                 List<List<Integer>> down, List<List<Integer>> up) {
        for (int i = 0; i < n; i++) { down.add(new ArrayList<>()); up.add(new ArrayList<>()); }
        List<int[]> ordered = new ArrayList<>();
        for (int[] e : hier) ordered.add(new int[]{e[0], e[1], Integer.MAX_VALUE});
        List<int[]> u = new ArrayList<>(usage);
        u.sort(Comparator.comparingInt((int[] e) -> -e[2]));
        ordered.addAll(u);
        for (int[] e : ordered) {
            int a = e[0], b = e[1];
            if (a == b || down.get(a).contains(b)) continue;
            if (reaches(down, b, a)) continue; // замкнуло бы цикл
            down.get(a).add(b);
            up.get(b).add(a);
        }
    }

    private static void assignLayers(int n, List<List<Integer>> down, List<List<Integer>> up, int[] layer) {
        Arrays.fill(layer, 0);
        int[] indeg = new int[n];
        for (int i = 0; i < n; i++) indeg[i] = up.get(i).size();
        List<Integer> topo = new ArrayList<>();
        for (int i = 0; i < n; i++) if (indeg[i] == 0) topo.add(i);
        for (int k = 0; k < topo.size(); k++) {
            int v = topo.get(k);
            for (int c : down.get(v)) {
                layer[c] = Math.max(layer[c], layer[v] + 1);
                if (--indeg[c] == 0) topo.add(c);
            }
        }
        for (int k = topo.size() - 1; k >= 0; k--) { // истоки — вплотную к потомкам
            int v = topo.get(k);
            if (up.get(v).isEmpty() && !down.get(v).isEmpty()) {
                int min = Integer.MAX_VALUE;
                for (int c : down.get(v)) min = Math.min(min, layer[c]);
                layer[v] = min - 1;
            }
        }
    }

    /** Расставляет строку слева направо без перекрытий, по возможности около желаемых центров. */
    private static void pack(List<Integer> row, int[] w, double[] cx, double[] desired) {
        int m = row.size();
        double[] c = new double[m];
        double cursor = 0;
        for (int i = 0; i < m; i++) {
            int v = row.get(i);
            double want = desired == null ? cursor + w[v] / 2.0 : desired[v];
            double minC = (i == 0 ? Double.NEGATIVE_INFINITY
                    : c[i - 1] + w[row.get(i - 1)] / 2.0 + GAP_X + w[v] / 2.0);
            c[i] = Math.max(want, minC);
            cursor = c[i] + w[v] / 2.0 + GAP_X;
        }
        // сдвиг всей строки к среднему желаемому положению (тесная упаковка могла уехать вправо)
        if (desired != null) {
            double shift = 0;
            for (int i = 0; i < m; i++) shift += desired[row.get(i)] - c[i];
            shift /= m;
            for (int i = 0; i < m; i++) c[i] += shift;
        }
        for (int i = 0; i < m; i++) cx[row.get(i)] = c[i];
    }

    private static void updatePositions(List<List<Integer>> rowsOfLayer, double[] pos) {
        for (List<Integer> row : rowsOfLayer) {
            for (int i = 0; i < row.size(); i++) {
                pos[row.get(i)] = row.size() == 1 ? 0.5 : (double) i / (row.size() - 1);
            }
        }
    }

    private static boolean reaches(List<List<Integer>> down, int from, int to) {
        boolean[] seen = new boolean[down.size()];
        List<Integer> stack = new ArrayList<>();
        stack.add(from);
        seen[from] = true;
        while (!stack.isEmpty()) {
            int v = stack.remove(stack.size() - 1);
            if (v == to) return true;
            for (int c : down.get(v)) if (!seen[c]) { seen[c] = true; stack.add(c); }
        }
        return false;
    }

    private static int snap10(double v) {
        return (int) (Math.round(v / 10.0) * 10);
    }
}
