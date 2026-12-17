import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.dblp.mmdb.Field;
import org.dblp.mmdb.Person;
import org.dblp.mmdb.PersonName;
import org.dblp.mmdb.Publication;
import org.dblp.mmdb.RecordDb;

/**
 * Exports DBLP persons, publications and authorship to CSV, identified by
 * their DBLP keys. Numeric IDs are assigned later by load.py.
 *
 * Usage: java -Xmx16G -DentityExpansionLimit=10000000 \
 *          -cp mmdb-2019-04-29.jar DblpExport.java <dblp.xml.gz> <dblp.dtd> <out_dir>
 */
public class DblpExport {
    public static void main(String[] args) throws Exception {
        if (args.length != 3) {
            System.err.println("usage: DblpExport <dblp.xml.gz> <dblp.dtd> <out_dir>");
            System.exit(1);
        }
        Path outDir = Path.of(args[2]);
        Files.createDirectories(outDir);

        System.out.println("Parsing " + args[0]);
        RecordDb dblp = RecordDb.fromGzip(args[0], args[1], false);
        System.out.println("Persons: " + dblp.numberOfPersons()
                + ", publications: " + dblp.numberOfPublications());

        long persons = 0;
        try (BufferedWriter out = writer(outDir.resolve("person.csv"))) {
            out.write("key,name\n");
            for (Person person : dblp.getPersons()) {
                writeRow(out, person.getKey(), person.getPrimaryName().name());
                persons++;
            }
        }

        long publications = 0;
        long authorships = 0;
        long unresolved = 0;
        try (BufferedWriter pubOut = writer(outDir.resolve("publication.csv"));
                BufferedWriter authOut = writer(outDir.resolve("has_author.csv"))) {
            pubOut.write("key,title\n");
            authOut.write("publication_key,person_key\n");
            for (Publication publ : dblp.getPublications()) {
                String title = publ.fields("title").map(Field::value).findFirst().orElse(null);
                writeRow(pubOut, publ.getKey(), title);
                publications++;

                // Authors only, editors are deliberately excluded.
                for (Field author : publ.getFields("author")) {
                    PersonName name = dblp.getPersonName(author.value());
                    if (name == null || !name.hasPerson()) {
                        unresolved++;
                        continue;
                    }
                    writeRow(authOut, publ.getKey(), name.getPerson().getKey());
                    authorships++;
                }
            }
        }

        System.out.println("Wrote " + persons + " persons, " + publications
                + " publications, " + authorships + " authorships ("
                + unresolved + " unresolved author names)");
    }

    private static BufferedWriter writer(Path path) throws IOException {
        return Files.newBufferedWriter(path, StandardCharsets.UTF_8);
    }

    private static void writeRow(BufferedWriter out, String a, String b) throws IOException {
        out.write(quote(a));
        out.write(',');
        out.write(quote(b));
        out.write('\n');
    }

    /** RFC 4180 quoting; null becomes an empty (unquoted) field. */
    private static String quote(String s) {
        if (s == null) {
            return "";
        }
        return '"' + s.replace("\"", "\"\"") + '"';
    }
}
