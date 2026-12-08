package org.example.output;

import org.example.constants.FriFormat;
import org.example.diagram.ClassDiagram;
import org.example.diagram.IdGenerator;

import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Пишет диаграмму в архив UMLFri2 {@code .frip2} (zip: mimetype, version, solution.xml, project/*.xml). */
public final class FriDiagramSerializer implements DiagramSerializer {
    private final IdGenerator ids;

    public FriDiagramSerializer(IdGenerator ids) {
        this.ids = ids;
    }

    @Override
    public void write(ClassDiagram diagram, String projectName, Path target) throws IOException {
        Path parent = target.toAbsolutePath().getParent();
        if (parent != null) Files.createDirectories(parent);

        String projectId = ids.next();
        String projectXml = new FriProjectXml(diagram, projectName, ids).project(projectId);
        String solutionXml = FriProjectXml.solution(ids.next(), projectId);

        try (OutputStream fos = Files.newOutputStream(target);
             BufferedOutputStream bos = new BufferedOutputStream(fos);
             ZipOutputStream zip = new ZipOutputStream(bos)) {
            // mimetype обязан идти первым и без сжатия — по нему формат распознаётся
            storeRaw(zip, FriFormat.MIMETYPE_ENTRY, FriFormat.MIMETYPE_VALUE);
            deflate(zip, FriFormat.VERSION_ENTRY, FriFormat.VERSION_VALUE);
            deflate(zip, FriFormat.SOLUTION_ENTRY, solutionXml);
            deflate(zip, FriFormat.PROJECT_ENTRY_PREFIX + projectId + FriFormat.PROJECT_ENTRY_SUFFIX, projectXml);
        }
    }

    private static void storeRaw(ZipOutputStream zip, String name, String content) throws IOException {
        byte[] data = content.getBytes(StandardCharsets.UTF_8);
        ZipEntry e = new ZipEntry(name);
        e.setMethod(ZipEntry.STORED);
        e.setSize(data.length);
        e.setCompressedSize(data.length);
        CRC32 crc = new CRC32();
        crc.update(data);
        e.setCrc(crc.getValue());
        zip.putNextEntry(e);
        zip.write(data);
        zip.closeEntry();
    }

    private static void deflate(ZipOutputStream zip, String name, String content) throws IOException {
        ZipEntry e = new ZipEntry(name);
        e.setMethod(ZipEntry.DEFLATED);
        zip.putNextEntry(e);
        zip.write(content.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }
}
