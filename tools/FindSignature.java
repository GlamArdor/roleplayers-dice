import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Prints the intermediary signature of one member in one version.
 *
 * <p>Used to answer "what shape does this method have over there", which is the question every
 * cross-version mixin target comes down to.
 *
 * <pre>java -cp build/tools-compat FindSignature build/mappings/1.21.9.jar method_1601</pre>
 */
public final class FindSignature {

	public static void main(String[] args) throws Exception {
		Path jar = Path.of(args[0]);
		String wanted = args[1];
		String text;
		try (ZipFile zip = new ZipFile(jar.toFile())) {
			ZipEntry entry = zip.getEntry("mappings/mappings.tiny");
			try (InputStream in = zip.getInputStream(entry)) {
				text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
			}
		}
		Map<String, String> classes = new HashMap<>();
		for (String line : text.lines().toList()) {
			if (line.startsWith("c\t")) {
				String[] parts = line.split("\t");
				if (parts.length >= 3) {
					classes.put(parts[1], parts[2]);
				}
			}
		}
		String owner = "?";
		for (String line : text.lines().toList()) {
			if (line.startsWith("c\t")) {
				owner = line.split("\t")[2];
				continue;
			}
			if (!line.startsWith("\tm\t") && !line.startsWith("\tf\t")) {
				continue;
			}
			String[] parts = line.split("\t");
			if (parts.length >= 5 && parts[4].equals(wanted)) {
				System.out.println(owner + "  " + parts[4] + translate(parts[2], classes));
			}
		}
	}

	private static String translate(String descriptor, Map<String, String> classes) {
		StringBuilder out = new StringBuilder();
		int i = 0;
		while (i < descriptor.length()) {
			char c = descriptor.charAt(i);
			if (c != 'L') {
				out.append(c);
				i++;
				continue;
			}
			int end = descriptor.indexOf(';', i);
			String owner = descriptor.substring(i + 1, end);
			out.append('L').append(classes.getOrDefault(owner, owner)).append(';');
			i = end + 1;
		}
		return out.toString();
	}
}
