package org.example;
import org.example.constants.Anchor;

public class Main {
    public static void main(String[] args) throws Exception {
        String srcdir = "path/to/file";
        String compdir = "path/to/compile/project";
        String outout = "path/output/file.frip2"; // with .frip2 || or "-"
        String prName = "Name project in UML";
        String var = "12"; //how much to change the diagram
        String ac = Anchor.MIDDLE.toString();
        App.main(new String[]{srcdir, outout,prName,compdir,var,ac});

    }
}
