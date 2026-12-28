/**
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements. See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership. The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License. You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied. See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */
package org.apache.fineract.infrastructure.core.service.migration.aggregation;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Archives the standalone changesets that shipped in a release, once the aggregated changelogs replace them.
 * <p>
 * Starting from {@code db.changelog-master.xml}, it follows every {@code <include>} through the master changelogs of
 * {@code fineract-provider} and the modules, and archives:
 * <ul>
 * <li>every changelog file that has changesets (not includes) and was in the release, that is in the given git ref (for
 * example the {@code 1.17.0} tag), so changesets added after the release stay where they are. A file of the release
 * that got changesets after the release is not archived: the plan fails, because those changesets would never run, and
 * they have to move to a new file first;</li>
 * <li>the changelogs included only for the {@code initial_switch} context, with everything they include;</li>
 * <li>the extra directories given (by default the {@code upgrades/} changelogs, which nothing includes).</li>
 * </ul>
 * It keeps the master changelogs as include points (their includes of archived files are removed, line by line, so the
 * rest of the file stays as it is), also once they include nothing more, the {@code includeAll} of the custom
 * changelogs, and every changelog that has a fixed {@code logicalFilePath}: the release markers, the guard and the
 * aggregated changelogs themselves.
 * <p>
 * Changelogs outside the tree of {@code db.changelog-master.xml} that include an archived file (the QueryDSL code
 * generation's master, test changelogs) are listed, and the archive is not applied while there are any: removing their
 * includes would leave them with a partial schema, so they have to be changed first, for example to include the
 * aggregated changelogs.
 * <p>
 * An archived file keeps its content and its path below {@code src/main/resources}, under the archive directory of its
 * own module (by default {@code src/archive}, outside the jar, so Liquibase can't load it by mistake; a moved changeset
 * would count as a new one and run again).
 * <p>
 * Without {@code apply} it only prints what it would do. Arguments:
 * {@code <repository root> <release git ref|-> <archive dir> <extra dirs, comma separated|default|-> <apply: true|false>}.
 */
public final class ChangelogArchiver {

    private static final System.Logger LOG = System.getLogger(ChangelogArchiver.class.getName());

    static final String RESOURCES = "src/main/resources";
    static final String MASTER_CHANGELOG = "fineract-provider/" + RESOURCES + "/db/changelog/db.changelog-master.xml";
    static final String DEFAULT_EXTRA_DIRS = "fineract-provider/" + RESOURCES + "/db/changelog/tenant/upgrades,fineract-provider/"
            + RESOURCES + "/db/changelog/tenant-store/upgrades";

    private static final Pattern INCLUDE = Pattern.compile("<include\\s[^>]*?/>");
    private static final Pattern ATTRIBUTE = Pattern.compile("([A-Za-z]+)\\s*=\\s*\"([^\"]*)\"");
    private static final Pattern INITIAL_SWITCH_ONLY = Pattern.compile("(?:^|\\band\\b)\\s*initial_switch\\s*(?:$|\\band\\b)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern CHANGE_SET = Pattern.compile("<changeSet\\b[^>]*>");
    private static final Pattern COMMENT = Pattern.compile("<!--.*?-->", Pattern.DOTALL);
    private static final Pattern LOGICAL_FILE_PATH = Pattern.compile("<databaseChangeLog\\b[^>]*\\blogicalFilePath\\s*=", Pattern.DOTALL);

    private ChangelogArchiver() {}

    public static void main(String[] args) throws Exception {
        if (args.length != 5) {
            throw new IllegalArgumentException("Usage: ChangelogArchiver <repository root> <release git ref|-> <archive dir> "
                    + "<extra dirs, comma separated|default|-> <apply: true|false>");
        }
        Path root = Path.of(args[0]).toAbsolutePath().normalize();
        Release release = "-".equals(args[1]) ? null : Release.gitRef(root, args[1]);
        String extra = "default".equals(args[3]) ? DEFAULT_EXTRA_DIRS : args[3];
        List<String> extraDirs = "-".equals(extra) ? List.of() : List.of(extra.split(","));
        Plan plan = plan(root, release, args[2], extraDirs);
        LOG.log(System.Logger.Level.INFO, "Archive plan:\n{0}", plan.describe(root));
        if (Boolean.parseBoolean(args[4])) {
            plan.apply();
            LOG.log(System.Logger.Level.INFO, "Done. Check it with: git add -A && git diff --cached -M --stat");
        } else {
            LOG.log(System.Logger.Level.INFO, "Dry run, nothing changed. Run again with -ParchiveApply=true to move the files.");
        }
    }

    /**
     * The changelog moves and include removals, in the order they were found.
     */
    record Plan(Map<Path, Path> moves, Map<Path, List<String>> removedIncludes, List<Path> kept,
            Map<Path, List<String>> includesOutsideTheMaster) {

        String describe(Path root) {
            StringBuilder text = new StringBuilder();
            Map<String, Integer> perDirectory = new TreeMap<>();
            moves.keySet().forEach(file -> perDirectory.merge(root.relativize(file.getParent()).toString(), 1, Integer::sum));
            text.append("Files to archive: ").append(moves.size()).append('\n');
            perDirectory.forEach((directory, count) -> text.append("  ").append(count).append("  ").append(directory).append('\n'));
            text.append("Include lines to remove: ").append(removedIncludes.values().stream().mapToInt(List::size).sum()).append('\n');
            removedIncludes.forEach(
                    (master, lines) -> text.append("  ").append(lines.size()).append("  ").append(root.relativize(master)).append('\n'));
            text.append("Reached but kept (not in the release, a fixed logicalFilePath, or a master that includes nothing): ")
                    .append(kept.size()).append('\n');
            kept.forEach(file -> text.append("  ").append(root.relativize(file)).append('\n'));
            if (!includesOutsideTheMaster.isEmpty()) {
                text.append("Changelogs outside ").append(MASTER_CHANGELOG)
                        .append(" that include files to archive (change them first, the archive can't be applied before). "
                                + "Replace these includes with the aggregated changelogs; keeping them next to the aggregated files "
                                + "creates every object twice:\n");
                includesOutsideTheMaster.forEach((changelog, lines) -> {
                    text.append("  ").append(root.relativize(changelog)).append('\n');
                    lines.forEach(line -> text.append("      ").append(line.trim()).append('\n'));
                });
            }
            return text.toString();
        }

        void apply() throws IOException {
            if (!includesOutsideTheMaster.isEmpty()) {
                throw new IllegalStateException(
                        "Not applied: these changelogs include files to archive. Replace those includes with the aggregated changelogs first: "
                                + includesOutsideTheMaster.keySet());
            }
            // Every master is checked before any file changes, so a failure leaves the tree as it was.
            Map<Path, String> rewritten = new LinkedHashMap<>();
            for (Map.Entry<Path, List<String>> entry : removedIncludes.entrySet()) {
                rewritten.put(entry.getKey(),
                        withoutLines(entry.getKey(), Files.readString(entry.getKey(), StandardCharsets.UTF_8), entry.getValue()));
            }
            for (Map.Entry<Path, String> entry : rewritten.entrySet()) {
                Files.writeString(entry.getKey(), entry.getValue(), StandardCharsets.UTF_8);
            }
            for (Map.Entry<Path, Path> move : moves.entrySet()) {
                Files.createDirectories(move.getValue().getParent());
                Files.move(move.getKey(), move.getValue());
            }
        }
    }

    /**
     * The content without the given lines. Each line keeps its own line ending (LF or CRLF), and the lines to remove
     * match with or without a trailing CR.
     */
    static String withoutLines(Path file, String content, List<String> linesToRemove) {
        List<String> lines = new ArrayList<>(List.of(content.split("(?<=\n)", -1)));
        for (String line : linesToRemove) {
            String wanted = stripLineEnd(line);
            int index = -1;
            for (int i = 0; i < lines.size() && index < 0; i++) {
                if (stripLineEnd(lines.get(i)).equals(wanted)) {
                    index = i;
                }
            }
            if (index < 0) {
                throw new IllegalStateException("Line not found in " + file + ": " + wanted);
            }
            lines.remove(index);
        }
        return String.join("", lines);
    }

    private static String stripLineEnd(String line) {
        return line.replaceFirst("\r?\n?$", "");
    }

    /**
     * The changelogs of a release: which files it had, and what was in them.
     */
    interface Release {

        boolean contains(String path);

        String read(String path) throws IOException;

        static Release gitRef(Path root, String ref) throws IOException {
            Set<String> files = filesInGitRef(root, ref);
            return new Release() {

                @Override
                public boolean contains(String path) {
                    return files.contains(path);
                }

                @Override
                public String read(String path) throws IOException {
                    return git(root, "show", ref + ":" + path);
                }
            };
        }
    }

    static Plan plan(Path root, Release release, String archiveDir, List<String> extraDirs) throws IOException {
        if (Path.of(archiveDir).normalize().startsWith(RESOURCES)) {
            throw new IllegalArgumentException("The archive must be outside " + RESOURCES
                    + ", or Liquibase could load an archived changelog again as a new one: " + archiveDir);
        }
        List<Path> resourceRoots = resourceRoots(root);
        Map<Path, Path> moves = new LinkedHashMap<>();
        Map<Path, List<String>> removedIncludes = new LinkedHashMap<>();
        Set<Path> kept = new LinkedHashSet<>();
        Context context = new Context(root, release, archiveDir, resourceRoots, moves, removedIncludes, kept);
        Set<Path> visited = new LinkedHashSet<>();
        walk(context, root.resolve(MASTER_CHANGELOG), false, visited);
        for (String extraDir : extraDirs) {
            Path directory = root.resolve(extraDir.trim()).normalize();
            if (!Files.isDirectory(directory)) {
                // Gone once an earlier archive moved its files (git keeps no empty directories).
                LOG.log(System.Logger.Level.INFO, "No directory {0}, nothing to archive there", directory);
                continue;
            }
            try (Stream<Path> files = Files.walk(directory)) {
                files.filter(file -> Files.isRegularFile(file) && !moves.containsKey(file)).sorted()
                        .forEach(file -> moves.put(file, archivePath(root, file, archiveDir)));
            }
        }
        for (Path target : moves.values()) {
            if (Files.exists(target)) {
                throw new IllegalStateException("Already in the archive: " + target);
            }
        }
        return new Plan(moves, removedIncludes, new ArrayList<>(kept), includesOutsideTheMaster(root, resourceRoots, visited, moves));
    }

    /**
     * The include lines, per changelog, of the changelogs outside the tree of {@code db.changelog-master.xml} that
     * include a file to archive. Looks at the changelogs in every resources directory of every module (main, test, test
     * fixtures). An include relative to its changelog that isn't next to it is looked up on the classpath, the way the
     * QueryDSL code generation reads its master from the merged resources of several modules.
     */
    static Map<Path, List<String>> includesOutsideTheMaster(Path root, List<Path> resourceRoots, Set<Path> visited, Map<Path, Path> moves)
            throws IOException {
        Map<Path, List<String>> found = new TreeMap<>();
        for (Path resourceRoot : allResourceRoots(root)) {
            List<Path> changelogs;
            try (Stream<Path> files = Files.walk(resourceRoot)) {
                changelogs = files.filter(file -> file.toString().endsWith(".xml") && Files.isRegularFile(file)).sorted().toList();
            }
            for (Path changelog : changelogs) {
                if (visited.contains(changelog) || moves.containsKey(changelog)) {
                    continue;
                }
                String content = Files.readString(changelog, StandardCharsets.UTF_8);
                if (!content.contains("<databaseChangeLog")) {
                    continue;
                }
                for (String line : includeLines(content)) {
                    Matcher include = INCLUDE.matcher(line);
                    include.find();
                    Map<String, String> attributes = attributes(include.group());
                    if (attributes.containsKey("file")
                            && includedFiles(changelog, resourceRoot, attributes, resourceRoots).stream().anyMatch(moves::containsKey)) {
                        found.computeIfAbsent(changelog, file -> new ArrayList<>()).add(line);
                    }
                }
            }
        }
        return found;
    }

    /**
     * The files an include of a changelog outside the master's tree can point at.
     */
    private static List<Path> includedFiles(Path changelog, Path ownResourceRoot, Map<String, String> attributes,
            List<Path> resourceRoots) {
        String file = attributes.get("file");
        String classpathPath;
        if (Boolean.parseBoolean(attributes.get("relativeToChangelogFile"))) {
            Path nextToIt = changelog.getParent().resolve(file).normalize();
            if (Files.isRegularFile(nextToIt)) {
                return List.of(nextToIt);
            }
            classpathPath = ownResourceRoot.relativize(changelog.getParent()).resolve(file).normalize().toString().replace('\\', '/');
        } else {
            classpathPath = file.replaceFirst("^classpath:", "").replaceFirst("^/+", "");
        }
        List<Path> roots = new ArrayList<>(resourceRoots);
        roots.add(ownResourceRoot);
        return roots.stream().map(resourceRoot -> resourceRoot.resolve(classpathPath).normalize()).filter(Files::isRegularFile).distinct()
                .toList();
    }

    /**
     * Visits one changelog: a master (a changelog with includes) has its includes followed, any other changelog is
     * archived if it was in the release.
     */
    private record Context(Path root, Release release, String archiveDir, List<Path> resourceRoots, Map<Path, Path> moves,
            Map<Path, List<String>> removedIncludes, Set<Path> kept) {
    }

    private static void walk(Context context, Path changelog, boolean initialSwitchOnly, Set<Path> visited) throws IOException {
        Path root = context.root();
        Release release = context.release();
        Map<Path, Path> moves = context.moves();
        if (!visited.add(changelog)) {
            throw new IllegalStateException("Included more than once: " + changelog);
        }
        String content = Files.readString(changelog, StandardCharsets.UTF_8);
        String path = root.relativize(changelog).toString().replace('\\', '/');
        boolean archived = initialSwitchOnly || (!LOGICAL_FILE_PATH.matcher(content).find() && (release == null || release.contains(path)));
        List<String> includeLines = includeLines(content);
        if (includeLines.isEmpty()) {
            // Keep empty masters and the optional extension migration, which retries on later startups.
            if (!initialSwitchOnly
                    && (changeSetKeys(content).isEmpty() || path.endsWith("/0301_add_client_text_search_trigram_indexes.xml"))) {
                context.kept().add(changelog);
            } else if (archived) {
                if (release != null && !initialSwitchOnly) {
                    checkNoChangeSetsAfterRelease(path, content, release.read(path));
                }
                moves.put(changelog, archivePath(root, changelog, context.archiveDir()));
            } else {
                context.kept().add(changelog);
            }
            return;
        }
        for (String line : includeLines) {
            Matcher include = INCLUDE.matcher(line);
            include.find();
            Map<String, String> attributes = attributes(include.group());
            Path target = resolve(changelog, attributes, context.resourceRoots());
            boolean targetInitialSwitchOnly = initialSwitchOnly
                    || INITIAL_SWITCH_ONLY.matcher(attributes.getOrDefault("context", "")).find();
            walk(context, target, targetInitialSwitchOnly, visited);
            if (moves.containsKey(target) && !initialSwitchOnly) {
                context.removedIncludes().computeIfAbsent(changelog, file -> new ArrayList<>()).add(line);
            }
        }
        if (initialSwitchOnly) {
            moves.put(changelog, archivePath(root, changelog, context.archiveDir()));
        }
    }

    /**
     * A changelog that shipped in the release must not have changesets the release did not have. Archiving it would
     * take them along, so they would never run.
     */
    static void checkNoChangeSetsAfterRelease(String path, String content, String releaseContent) {
        Set<String> added = changeSetKeys(content);
        added.removeAll(changeSetKeys(releaseContent));
        if (!added.isEmpty()) {
            throw new IllegalStateException(path + " has changesets that were added after the release: " + added
                    + ". Move them to a new changelog file first; archiving the file would leave them out.");
        }
    }

    /**
     * The {@code author:id} of every changeset of a changelog, outside comments.
     */
    static Set<String> changeSetKeys(String content) {
        Set<String> keys = new LinkedHashSet<>();
        Matcher changeSet = CHANGE_SET.matcher(COMMENT.matcher(content).replaceAll(""));
        while (changeSet.find()) {
            Map<String, String> attributes = attributes(changeSet.group());
            keys.add(attributes.get("author") + ":" + attributes.get("id"));
        }
        return keys;
    }

    /**
     * The lines of a changelog that hold an {@code <include>}, outside comments. Each include must be on a line of its
     * own, so the line can be removed without touching the rest of the file.
     */
    static List<String> includeLines(String content) {
        List<String> lines = new ArrayList<>();
        boolean inComment = false;
        for (String line : content.split("\n", -1)) {
            String code = line;
            if (inComment) {
                int end = code.indexOf("-->");
                if (end < 0) {
                    continue;
                }
                code = code.substring(end + 3);
                inComment = false;
            }
            code = code.replaceAll("<!--.*?-->", "");
            int start = code.indexOf("<!--");
            if (start >= 0) {
                code = code.substring(0, start);
                inComment = true;
            }
            if (code.contains("<include ") || code.contains("<include\t") || code.trim().equals("<include")) {
                Matcher include = INCLUDE.matcher(code);
                if (!include.find() || !code.replace(include.group(), "").isBlank()) {
                    throw new IllegalStateException("An <include> must be alone on its line: " + line);
                }
                lines.add(line);
            }
        }
        return lines;
    }

    static Map<String, String> attributes(String element) {
        Map<String, String> attributes = new LinkedHashMap<>();
        Matcher attribute = ATTRIBUTE.matcher(element);
        while (attribute.find()) {
            attributes.put(attribute.group(1), attribute.group(2));
        }
        return attributes;
    }

    /**
     * The file an include points at: next to the including changelog with {@code relativeToChangelogFile}, otherwise a
     * classpath path, looked up in the {@code src/main/resources} of every module.
     */
    private static Path resolve(Path changelog, Map<String, String> attributes, List<Path> resourceRoots) {
        String file = attributes.get("file");
        if (file == null) {
            throw new IllegalStateException("Include without a file in " + changelog);
        }
        if (Boolean.parseBoolean(attributes.get("relativeToChangelogFile"))) {
            Path target = changelog.getParent().resolve(file).normalize();
            if (!Files.isRegularFile(target)) {
                throw new IllegalStateException("Included file not found: " + target);
            }
            return target;
        }
        String classpathPath = file.replaceFirst("^classpath:", "").replaceFirst("^/+", "");
        List<Path> matches = resourceRoots.stream().map(resourceRoot -> resourceRoot.resolve(classpathPath)).filter(Files::isRegularFile)
                .toList();
        if (matches.size() != 1) {
            throw new IllegalStateException("Expected one module with " + classpathPath + ", found " + matches);
        }
        return matches.get(0);
    }

    private static List<Path> resourceRoots(Path root) throws IOException {
        try (Stream<Path> modules = Files.list(root)) {
            return modules.map(module -> module.resolve(RESOURCES)).filter(Files::isDirectory).sorted().toList();
        }
    }

    /**
     * Every {@code src/<source set>/resources} directory of every module.
     */
    private static List<Path> allResourceRoots(Path root) throws IOException {
        List<Path> roots = new ArrayList<>();
        try (Stream<Path> modules = Files.list(root)) {
            for (Path sources : modules.map(module -> module.resolve("src")).filter(Files::isDirectory).sorted().toList()) {
                try (Stream<Path> sourceSets = Files.list(sources)) {
                    sourceSets.map(sourceSet -> sourceSet.resolve("resources")).filter(Files::isDirectory).sorted().forEach(roots::add);
                }
            }
        }
        return roots;
    }

    /**
     * Where a file goes: the same path below the archive directory of its module as it had below
     * {@code src/main/resources}.
     */
    static Path archivePath(Path root, Path file, String archiveDir) {
        Path relative = root.relativize(file);
        int resources = relative.toString().replace('\\', '/').indexOf("/" + RESOURCES + "/");
        if (resources < 0) {
            throw new IllegalStateException("Not in a " + RESOURCES + " directory: " + file);
        }
        Path module = root.resolve(relative.toString().substring(0, resources));
        return module.resolve(archiveDir).resolve(module.resolve(RESOURCES).relativize(file));
    }

    /**
     * The files in a git ref, relative to the repository root.
     */
    static Set<String> filesInGitRef(Path root, String ref) throws IOException {
        return new LinkedHashSet<>(List.of(git(root, "ls-tree", "-r", "--name-only", ref).split("\n")));
    }

    static void verifyReleaseChangelogs(Path root, String version) throws IOException {
        String tag = "refs/tags/" + version;
        String commit = git(root, "rev-parse", "--verify", "--end-of-options", tag + "^{commit}").strip();
        String changelogs = ":(glob)**/src/main/resources/db/**";
        String changed = git(root, "diff", "--no-ext-diff", "--name-only", commit, "--", changelogs);
        String added = git(root, "ls-files", "--others", "--exclude-standard", "--", changelogs);
        if (!changed.isBlank() || !added.isBlank()) {
            throw new IllegalStateException("Generate from " + tag + ". Database resources differ:\n" + changed + added);
        }
    }

    private static String git(Path root, String... args) throws IOException {
        List<String> command = new ArrayList<>(List.of("git", "-C", root.toString()));
        command.addAll(List.of(args));
        Process git = new ProcessBuilder(command).redirectErrorStream(true).start();
        String output;
        try (InputStream in = git.getInputStream()) {
            output = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        try {
            if (git.waitFor() != 0) {
                throw new IllegalArgumentException(String.join(" ", command) + " failed: " + output);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted: " + String.join(" ", command), e);
        }
        return output;
    }
}
