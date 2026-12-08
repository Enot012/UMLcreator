package org.example.constants;

/**
 * Идентификаторы формата UMLFri2 (.frip2) и метамодели infjavauml
 * (см. datalayer/savers/projectsaver.py и addons/infjavauml/metamodel в репозитории umlfri2).
 */
public final class FriFormat {
    private FriFormat() {}

    // ----- архив -----
    public static final String XML_NAMESPACE = "http://umlfri.org/v2/model.xsd";
    public static final String MIMETYPE_ENTRY = "mimetype";
    public static final String MIMETYPE_VALUE = "application/vnd.umlfri2.solution";
    public static final String VERSION_ENTRY = "version";
    public static final String VERSION_VALUE = "2.0.1";
    public static final String SOLUTION_ENTRY = "solution.xml";
    public static final String PROJECT_ENTRY_PREFIX = "project/";
    public static final String PROJECT_ENTRY_SUFFIX = ".xml";
    public static final String FILE_EXTENSION = ".frip2";

    // ----- метамодель -----
    public static final String METAMODEL_ID = "urn:umlfri.org:metamodel:infjavauml";
    public static final String METAMODEL_VERSION = "0.2.0";

    // ----- типы элементов -----
    public static final String ELEMENT_PACKAGE = "package";
    /** В метамодели только class; interface/enum/record — тот же class со стереотипом. */
    public static final String ELEMENT_CLASS = "class";
    public static final String DIAGRAM_CLASS = "class_diagram";

    // ----- идентификаторы атрибутов -----
    public static final String ATTR_NAME = "name";
    public static final String ATTR_STEREOTYPE = "stereotype";
    public static final String ATTR_ABSTRACT = "abstract";
    public static final String ATTR_NOTE = "note";
    public static final String ATTR_ATTRIBUTES = "attributes";
    public static final String ATTR_OPERATIONS = "operations";
    public static final String ATTR_PARAMETERS = "parameters";
    public static final String ATTR_TYPE = "type";
    public static final String ATTR_RETURN_TYPE = "rtype";
    public static final String ATTR_VISIBILITY = "visibility";
    public static final String ATTR_STATIC = "static";
    public static final String ATTR_DIRECTION = "direction";
    public static final String ATTR_DESTINATION = "destination";
    public static final String ATTR_CARDINALITY = "cardinality";

    // ----- значения -----
    /** Так umlfri2 сохраняет булево «истина». */
    public static final String TRUE = "True";
    /** Стереотип поля/метода с модификатором final. */
    public static final String STEREOTYPE_FINAL = "final";
    /** Кратность конца ассоциации «много» (коллекция или массив). */
    public static final String CARDINALITY_MANY = "*";

    // ----- пометки в note -----
    /** Начало note у блока библиотечного типа; по нему проверка отличает внешние типы. */
    public static final String NOTE_EXTERNAL = "external library type";
    public static final String NOTE_FQN_PREFIX = "FQN: ";
    public static final String NOTE_EXTENDS_PREFIX = "extends: ";
    public static final String NOTE_IMPLEMENTS_PREFIX = "implements: ";
    public static final String NOTE_ANNOTATIONS_PREFIX = "annotations: @";
}
