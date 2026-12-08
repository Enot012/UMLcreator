package org.example.diagram;

import org.example.constants.ConnectionType;
import org.example.constants.Direction;
import org.example.geometry.Point;

import java.util.List;

/** Связь между двумя блоками диаграммы. */
public final class Relation {
    private final String id;
    private final ConnectionType type;
    private final DiagramNode source;
    private final DiagramNode destination;
    private Direction direction = Direction.TO_DESTINATION;
    private String destinationCardinality = "";
    private List<Point> route = List.of();

    Relation(String id, ConnectionType type, DiagramNode source, DiagramNode destination) {
        this.id = id;
        this.type = type;
        this.source = source;
        this.destination = destination;
    }

    public String id() { return id; }
    public ConnectionType type() { return type; }
    public DiagramNode source() { return source; }
    public DiagramNode destination() { return destination; }
    public Direction direction() { return direction; }

    /** Кратность на стороне назначения; пустая строка — не задана. */
    public String destinationCardinality() { return destinationCardinality; }

    /** Промежуточные точки линии (без центров блоков); пусто — прямая. */
    public List<Point> route() { return route; }

    void setDirection(Direction direction) { this.direction = direction; }
    void setDestinationCardinality(String cardinality) { this.destinationCardinality = cardinality; }
    void setRoute(List<Point> route) { this.route = List.copyOf(route); }
}
