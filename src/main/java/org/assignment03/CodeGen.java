package org.assignment03;

import com.squareup.javapoet.*;
import org.w3c.dom.*;
import javax.lang.model.element.Modifier;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.File;
import java.nio.file.Paths;
import java.util.*;

public class CodeGen {

    public static void main(String[] args) throws Exception {

        File xml = new File("example.xml");
        Document doc = DocumentBuilderFactory.newInstance()
                .newDocumentBuilder()
                .parse(xml);

        doc.getDocumentElement().normalize();
        NodeList cells = doc.getElementsByTagName("mxCell");

        // 1) Collect classes (id -> name) + builders (name -> builder)
        Map<String, String> idToClass = new HashMap<>();
        Map<String, TypeSpec.Builder> builders = new HashMap<>();

        for (int i = 0; i < cells.getLength(); i++) {
            Element cell = (Element) cells.item(i);

            if (!"1".equals(cell.getAttribute("vertex"))) continue;
            if (!cell.getAttribute("style").contains("swimlane")) continue;

            String className = cell.getAttribute("value");
            if (className == null || className.isBlank()) continue;

            className = className.trim();
            idToClass.put(cell.getAttribute("id"), className);

            builders.putIfAbsent(className,
                    TypeSpec.classBuilder(className).addModifiers(Modifier.PUBLIC));
        }

        // 2) edgeId -> label ("has (N)", "is (N)" ...)
        Map<String, String> edgeLabel = new HashMap<>();
        for (int i = 0; i < cells.getLength(); i++) {
            Element cell = (Element) cells.item(i);
            String parent = cell.getAttribute("parent");
            String value = cell.getAttribute("value");
            if (parent != null && !parent.isBlank() && value != null && !value.isBlank()) {
                edgeLabel.put(parent, value.trim().toLowerCase());
            }
        }

        // 3) Apply relationships
        Set<String> addedAssoc = new HashSet<>(); // avoid duplicate fields
        for (int i = 0; i < cells.getLength(); i++) {
            Element cell = (Element) cells.item(i);
            if (!"1".equals(cell.getAttribute("edge"))) continue;

            String src = idToClass.get(cell.getAttribute("source")); // source class
            String tgt = idToClass.get(cell.getAttribute("target")); // target class
            if (src == null || tgt == null) continue;

            String label = edgeLabel.getOrDefault(cell.getAttribute("id"), "");

            if (label.startsWith("is")) {
                // inheritance: target extends source  (Customer extends Person)
                TypeSpec.Builder child = builders.get(tgt);
                if (child != null) child.superclass(ClassName.get("generated", src));
            }
            else if (label.startsWith("has")) {
                // association: source has a field of type target
                TypeSpec.Builder owner = builders.get(src);
                if (owner == null) continue;

                String fieldName = Character.toLowerCase(tgt.charAt(0)) + tgt.substring(1);
                String key = src + ":" + fieldName; // dedupe
                if (!addedAssoc.add(key)) continue;

                owner.addField(ClassName.get("generated", tgt), fieldName, Modifier.PRIVATE);
            }
        }

        // 4) Write all files
        for (TypeSpec.Builder b : builders.values()) {
            JavaFile.builder("generated", b.build())
                    .build()
                    .writeTo(Paths.get("generated"));
        }

        System.out.println("Classes and relationships generated.");
    }
}
