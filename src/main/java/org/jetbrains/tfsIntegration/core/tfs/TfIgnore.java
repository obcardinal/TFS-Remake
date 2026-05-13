package org.jetbrains.tfsIntegration.core.tfs;

import com.intellij.openapi.vcs.FilePath;
import com.intellij.openapi.vfs.VirtualFile;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import org.jetbrains.annotations.Nullable;

public final class TfIgnore {
   private static final String TFIGNORE = ".tfignore";
   private static final String TFVC_PRIVATE_DIRECTORY = "$tf";

   private TfIgnore() {
   }

   public static boolean isIgnored(FilePath path) {
      if (path == null) {
         return false;
      }
      return isIgnored(path.getPath(), path.isDirectory());
   }

   public static boolean isIgnored(VirtualFile file) {
      if (file == null) {
         return false;
      }
      return isIgnored(file.getPath(), file.isDirectory());
   }

   public static Context createContext() {
      return new Context();
   }

   static boolean isIgnored(String localPath, boolean directory) {
      Path path = normalizeLocalPath(localPath);
      return path != null && isIgnored(path, directory, null);
   }

   @Nullable
   private static Path normalizeLocalPath(String localPath) {
      if (localPath == null || localPath.length() == 0) {
         return null;
      }
      try {
         return Paths.get(localPath).toAbsolutePath().normalize();
      } catch (InvalidPathException e) {
         return null;
      }
   }

   private static boolean isIgnored(Path path, boolean directory, Context context) {
      if (isTfvcPrivateDirectoryPath(path)) {
         return true;
      }
      Path scanDir = directory ? path : path.getParent();
      if (scanDir == null) {
         return false;
      }

      boolean ignored = false;
      List<Path> dirs = context == null ? ancestorDirs(scanDir) : context.ancestorDirs(scanDir);
      for (Path dir : dirs) {
         Path ignoreFile = dir.resolve(TFIGNORE);
         List<Rule> rules = context == null ? loadRules(ignoreFile) : context.loadRules(ignoreFile);
         for (Rule rule : rules) {
            if (rule.matches(dir, path, directory)) {
               ignored = !rule.negated;
            }
         }
      }
      return ignored;
   }

   private static boolean isTfvcPrivateDirectoryPath(Path path) {
      for (Path segment : path) {
         if (TFVC_PRIVATE_DIRECTORY.equalsIgnoreCase(segment.toString())) {
            return true;
         }
      }
      return false;
   }

   private static List<Path> ancestorDirs(Path dir) {
      List<Path> dirs = new ArrayList<Path>();
      Path current = dir;
      while (current != null) {
         dirs.add(current);
         current = current.getParent();
      }
      Collections.reverse(dirs);
      return dirs;
   }

   private static List<Rule> loadRules(Path ignoreFile) {
      try {
         return Files.exists(ignoreFile)
            ? parse(ignoreFile, Files.readAllLines(ignoreFile, StandardCharsets.UTF_8))
            : Collections.<Rule>emptyList();
      } catch (IOException | SecurityException e) {
         return Collections.emptyList();
      }
   }

   private static List<Rule> parse(Path source, List<String> lines) {
      List<Rule> rules = new ArrayList<Rule>();
      for (int i = 0; i < lines.size(); i++) {
         String line = stripBom(lines.get(i)).trim();
         if (line.length() == 0 || line.startsWith("#")) {
            continue;
         }
         boolean negated = line.startsWith("!");
         if (negated) {
            line = line.substring(1).trim();
         }
         if (line.length() == 0 || line.startsWith("#")) {
            continue;
         }
         rules.add(new Rule(source, line, negated));
      }
      return rules;
   }

   private static String stripBom(String line) {
      if (line != null && line.length() > 0 && line.charAt(0) == '\uFEFF') {
         return line.substring(1);
      }
      return line;
   }

   private static String normalizePath(String text) {
      return text.replace('\\', '/').replaceAll("/+", "/").toLowerCase(Locale.ROOT);
   }

   private static String relativize(Path root, Path path) {
      try {
         return normalizePath(root.relativize(path).toString());
      } catch (IllegalArgumentException e) {
         return "";
      }
   }

   public static final class Context {
      private final Map<IgnorePathKey, Boolean> ignoredPaths = new HashMap<IgnorePathKey, Boolean>();
      private final Map<Path, List<Path>> ancestorDirs = new HashMap<Path, List<Path>>();
      private final Map<Path, List<Rule>> rules = new HashMap<Path, List<Rule>>();

      private Context() {
      }

      public boolean isIgnored(FilePath path) {
         if (path == null) {
            return false;
         }
         return isIgnored(path.getPath(), path.isDirectory());
      }

      public boolean isIgnored(VirtualFile file) {
         if (file == null) {
            return false;
         }
         return isIgnored(file.getPath(), file.isDirectory());
      }

      boolean isIgnored(String localPath, boolean directory) {
         Path path = normalizeLocalPath(localPath);
         if (path == null) {
            return false;
         }
         IgnorePathKey key = new IgnorePathKey(path, directory);
         Boolean cached = ignoredPaths.get(key);
         if (cached != null) {
            return cached.booleanValue();
         }
         boolean ignored = TfIgnore.isIgnored(path, directory, this);
         ignoredPaths.put(key, Boolean.valueOf(ignored));
         return ignored;
      }

      private List<Path> ancestorDirs(Path dir) {
         List<Path> dirs = ancestorDirs.get(dir);
         if (dirs == null) {
            dirs = TfIgnore.ancestorDirs(dir);
            ancestorDirs.put(dir, dirs);
         }
         return dirs;
      }

      private List<Rule> loadRules(Path ignoreFile) {
         if (rules.containsKey(ignoreFile)) {
            return rules.get(ignoreFile);
         }
         List<Rule> loaded = TfIgnore.loadRules(ignoreFile);
         rules.put(ignoreFile, loaded);
         return loaded;
      }
   }

   private static final class IgnorePathKey {
      private final Path path;
      private final boolean directory;

      private IgnorePathKey(Path path, boolean directory) {
         this.path = path;
         this.directory = directory;
      }

      public boolean equals(Object object) {
         if (this == object) {
            return true;
         }
         if (!(object instanceof IgnorePathKey)) {
            return false;
         }
         IgnorePathKey other = (IgnorePathKey)object;
         return directory == other.directory && path.equals(other.path);
      }

      public int hashCode() {
         return 31 * path.hashCode() + (directory ? 1 : 0);
      }
   }

   private static final class Rule {
      private final boolean negated;
      private final boolean rooted;
      private final String patternText;
      private final Pattern pattern;

      private Rule(Path source, String rawPattern, boolean negated) {
         this.negated = negated;
         String normalized = normalizePath(rawPattern.trim());
         this.rooted = normalized.startsWith("/");
         while (normalized.startsWith("/")) {
            normalized = normalized.substring(1);
         }
         this.patternText = normalized;
         this.pattern = Pattern.compile(globToRegex(normalized));
      }

      private boolean matches(Path root, Path path, boolean directory) {
         if (this.patternText.length() == 0) {
            return false;
         }
         String relative = relativize(root, path);
         if (relative.length() == 0) {
            return false;
         }
         if (this.rooted) {
            return matchesCandidate(relative, directory);
         }
         if (matchesCandidate(relative, directory)) {
            return true;
         }
         String[] segments = relative.split("/");
         for (int i = 1; i < segments.length; i++) {
            if (matchesCandidate(joinSuffix(segments, i), directory)) {
               return true;
            }
         }
         return false;
      }

      private boolean matchesCandidate(String candidate, boolean directory) {
         if (this.pattern.matcher(candidate).matches()) {
            return true;
         }
         return !hasWildcards(this.patternText)
             && (candidate.equals(this.patternText) || candidate.startsWith(this.patternText + "/"));
      }

      private static String joinSuffix(String[] segments, int start) {
         StringBuilder result = new StringBuilder();
         for (int i = start; i < segments.length; i++) {
            if (result.length() > 0) {
               result.append('/');
            }
            result.append(segments[i]);
         }
         return result.toString();
      }

      private static boolean hasWildcards(String pattern) {
         return pattern.indexOf('*') >= 0 || pattern.indexOf('?') >= 0;
      }

      private static String globToRegex(String glob) {
         StringBuilder regex = new StringBuilder();
         regex.append('^');
         for (int i = 0; i < glob.length(); i++) {
            char c = glob.charAt(i);
            if (c == '*') {
               regex.append("[^/]*");
            } else if (c == '?') {
               regex.append("[^/]");
            } else {
               if ("\\.[]{}()+-^$|".indexOf(c) >= 0) {
                  regex.append('\\');
               }
               regex.append(c);
            }
         }
         if (glob.indexOf('/') >= 0 && hasWildcards(glob)) {
            regex.append("(?:/.*)?");
         }
         regex.append('$');
         return regex.toString();
      }
   }
}
