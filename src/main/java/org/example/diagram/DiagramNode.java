package org.example.diagram;

import org.example.geometry.Rect;
import org.example.model.TypeModel;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Блок класса на диаграмме: тип, положение и исходящие связи. */
public final class DiagramNode {
    private final String id;
    private final TypeModel type;
    private final boolean external;
    private final DiagramNode outer;
    private final List<Relation> outgoing = new ArrayList<>();
    private final Set<String> resolvedRefs = new HashSet<>();
    private int index;
    private Rect bounds = new Rect(0, 0, 0, 0);

    DiagramNode(String id, TypeModel type, boolean external, DiagramNode outer) {
        this.id = id;
        this.type = type;
        this.external = external;
        this.outer = outer;
    }

    public String id() { return id; }
    public TypeModel type() { return type; }

    /** Блок библиотечного типа, на который ссылается extends/implements; в исходниках проекта его нет. */
    public boolean isExternal() { return external; }

    /** Охватывающий блок для вложенного типа, иначе {@code null}. */
    public DiagramNode outer() { return outer; }

    /** Связи, исходящие из этого блока (в формате umlfri2 они хранятся внутри блока-источника). */
    public List<Relation> outgoing() { return outgoing; }

    /** Записи extends/implements, которые превратились в связи; остальные описываются в note. */
    public Set<String> resolvedRefs() { return resolvedRefs; }

    /** Порядковый номер блока в {@link ClassDiagram#nodes()}. */
    public int index() { return index; }

    public Rect bounds() { return bounds; }

    void setIndex(int index) { this.index = index; }
    void setBounds(Rect bounds) { this.bounds = bounds; }
}
