package org.jetbrains.tfsIntegration.wit;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jetbrains.tfsIntegration.tfvc.Json;
import org.jetbrains.tfsIntegration.tfvc.TfvcException;

public final class WitRelationCaptureSanitizer {
  private static final String FIXED_AS_OF = "2000-01-01T00:00:00Z";
  private static final String URL_PREFIX = "https://dev.azure.example.invalid/_apis/wit/workItems/";
  private static final Pattern SAFE_REL = Pattern.compile("[A-Za-z0-9_.-]+");
  private static final Pattern WORK_ITEM_URL_ID = Pattern.compile("/workItems/(-?\\d+)(?:\\D|$)");

  public SanitizedCapture sanitizeBundle(String relationJson, String batchJson) throws TfvcException {
    rejectDangerousSecrets("relation", relationJson);
    rejectDangerousSecrets("workitemsbatch", batchJson);
    IdMapper idMapper = new IdMapper();
    Map<String, Object> relation = sanitizeRelationResult(Json.asObject(Json.parse(relationJson)), idMapper);
    Map<String, Object> batch = sanitizeWorkItemsBatch(Json.asObject(Json.parse(batchJson)), idMapper);
    String relationText = Json.stringify(relation);
    String batchText = Json.stringify(batch);
    WitRelationFixtureSecretScanner.assertClean("sanitized relation", relationText);
    WitRelationFixtureSecretScanner.assertClean("sanitized workitemsbatch", batchText);
    WitQueryResult.fromJson(Json.parse(relationText));
    parseWorkItemsBatch(batchText);
    return new SanitizedCapture(relationText, batchText);
  }

  public String sanitizeRelationResult(String relationJson) throws TfvcException {
    rejectDangerousSecrets("relation", relationJson);
    IdMapper idMapper = new IdMapper();
    String result = Json.stringify(sanitizeRelationResult(Json.asObject(Json.parse(relationJson)), idMapper));
    WitRelationFixtureSecretScanner.assertClean("sanitized relation", result);
    WitQueryResult.fromJson(Json.parse(result));
    return result;
  }

  public String sanitizeWorkItemsBatch(String batchJson) throws TfvcException {
    rejectDangerousSecrets("workitemsbatch", batchJson);
    IdMapper idMapper = new IdMapper();
    String result = Json.stringify(sanitizeWorkItemsBatch(Json.asObject(Json.parse(batchJson)), idMapper));
    WitRelationFixtureSecretScanner.assertClean("sanitized workitemsbatch", result);
    parseWorkItemsBatch(result);
    return result;
  }

  private Map<String, Object> sanitizeRelationResult(Map<String, Object> input, IdMapper idMapper) {
    Map<String, Object> result = new LinkedHashMap<String, Object>();
    String queryType = Json.asString(input.get("queryType"));
    if (hasText(queryType)) {
      result.put("queryType", queryType);
    }
    String queryResultType = Json.asString(input.get("queryResultType"));
    if (hasText(queryResultType)) {
      result.put("queryResultType", queryResultType);
    }
    result.put("asOf", FIXED_AS_OF);
    List<Object> relations = Json.asList(input.get("workItemRelations"));
    List<Object> sanitizedRelations = new ArrayList<Object>();
    for (Object rawRelation : relations) {
      sanitizedRelations.add(sanitizeRelation(Json.asObject(rawRelation), idMapper));
    }
    result.put("workItemRelations", sanitizedRelations);
    if (input.get("workItems") != null) {
      List<Object> workItems = Json.asList(input.get("workItems"));
      List<Object> sanitizedRefs = new ArrayList<Object>();
      for (Object rawReference : workItems) {
        sanitizedRefs.add(sanitizeReference(Json.asObject(rawReference), idMapper));
      }
      result.put("workItems", sanitizedRefs);
    }
    return result;
  }

  private Map<String, Object> sanitizeRelation(Map<String, Object> input, IdMapper idMapper) {
    Map<String, Object> result = new LinkedHashMap<String, Object>();
    Map<String, Object> source = input.get("source") == null ? null : Json.asObject(input.get("source"));
    Map<String, Object> target = input.get("target") == null ? null : Json.asObject(input.get("target"));
    if (source != null) {
      result.put("source", sanitizeReference(source, idMapper));
    }
    if (target == null) {
      throw new IllegalArgumentException("Captured WIT relation target is required.");
    }
    Map<String, Object> sanitizedTarget = sanitizeReference(target, idMapper);
    result.put("target", sanitizedTarget);
    String rel = Json.asString(input.get("rel"));
    if (hasText(rel)) {
      if (!SAFE_REL.matcher(rel).matches()) {
        throw new IllegalArgumentException("Unsafe WIT relation reference name: " + rel);
      }
      result.put("rel", rel);
    }
    if (source != null) {
      int sourceId = Json.asInteger(resultReference(result.get("source")).get("id"), 0);
      int targetId = Json.asInteger(sanitizedTarget.get("id"), 0);
      result.put("url", URL_PREFIX + sourceId + "/relations/" + targetId);
    }
    if (input.get("attributes") != null) {
      result.put("attributes", sanitizeAttributes(Json.asObject(input.get("attributes"))));
    }
    return result;
  }

  private Map<String, Object> sanitizeReference(Map<String, Object> input, IdMapper idMapper) {
    Integer originalId = Json.asIntegerOrNull(input.get("id"));
    if (originalId == null) {
      throw new IllegalArgumentException("Captured WIT endpoint id is required.");
    }
    Integer urlId = idFromUrl(Json.asString(input.get("url")));
    if (urlId != null && urlId.intValue() != originalId.intValue()) {
      throw new IllegalArgumentException("Captured WIT endpoint id does not match URL id.");
    }
    int mapped = idMapper.mapPositive(originalId.intValue());
    Map<String, Object> result = new LinkedHashMap<String, Object>();
    result.put("id", Integer.valueOf(mapped));
    result.put("url", URL_PREFIX + mapped);
    return result;
  }

  @SuppressWarnings("unchecked")
  private static Map<String, Object> resultReference(Object value) {
    return (Map<String, Object>) value;
  }

  private Map<String, Object> sanitizeAttributes(Map<String, Object> input) {
    Map<String, Object> result = new LinkedHashMap<String, Object>();
    for (Map.Entry<String, Object> entry : input.entrySet()) {
      Object value = entry.getValue();
      if (value instanceof Number || value instanceof Boolean) {
        result.put(entry.getKey(), value);
      } else if (value != null) {
        result.put(entry.getKey(), "Sanitized attribute");
      }
    }
    return result;
  }

  private Map<String, Object> sanitizeWorkItemsBatch(Map<String, Object> input, IdMapper idMapper) {
    List<Object> values = Json.asList(input.get("value"));
    List<Object> sanitizedValues = new ArrayList<Object>();
    for (Object rawValue : values) {
      sanitizedValues.add(sanitizeWorkItem(Json.asObject(rawValue), idMapper));
    }
    Map<String, Object> result = new LinkedHashMap<String, Object>();
    result.put("count", Integer.valueOf(sanitizedValues.size()));
    result.put("value", sanitizedValues);
    return result;
  }

  private Map<String, Object> sanitizeWorkItem(Map<String, Object> input, IdMapper idMapper) {
    Integer originalId = Json.asIntegerOrNull(input.get("id"));
    if (originalId == null) {
      throw new IllegalArgumentException("Captured WIT work item id is required.");
    }
    Integer urlId = idFromUrl(Json.asString(input.get("url")));
    if (urlId != null && urlId.intValue() != originalId.intValue()) {
      throw new IllegalArgumentException("Captured WIT work item id does not match URL id.");
    }
    int mappedId = idMapper.mapPositive(originalId.intValue());
    Map<String, Object> result = new LinkedHashMap<String, Object>();
    result.put("id", Integer.valueOf(mappedId));
    result.put("rev", Integer.valueOf(1));
    result.put("url", URL_PREFIX + mappedId);
    result.put("fields", sanitizeFields(Json.asObject(input.get("fields")), mappedId));
    return result;
  }

  private Map<String, Object> sanitizeFields(Map<String, Object> fields, int mappedId) {
    Map<String, Object> result = new LinkedHashMap<String, Object>();
    result.put("System.Id", Integer.valueOf(mappedId));
    result.put("System.Title", "Work item " + mappedId);
    result.put("System.State", "Active");
    result.put("System.WorkItemType", "Task");
    result.put("System.Reason", "New");
    result.put("System.Rev", Integer.valueOf(1));
    if (fields.get("System.AssignedTo") != null) {
      Map<String, Object> identity = new LinkedHashMap<String, Object>();
      identity.put("displayName", "Sample User");
      identity.put("uniqueName", "user@example.invalid");
      result.put("System.AssignedTo", identity);
    }
    return result;
  }

  private void rejectDangerousSecrets(String name, String raw) {
    List<String> findings = WitRelationFixtureSecretScanner.scanText(name, raw);
    List<String> fatal = new ArrayList<String>();
    for (String finding : findings) {
      if (finding.contains("token") ||
          finding.contains("Authorization") ||
          finding.contains("auth scheme") ||
          finding.contains("JWT") ||
          finding.contains("basic-auth")) {
        fatal.add(finding);
      }
    }
    if (!fatal.isEmpty()) {
      throw new IllegalArgumentException("Captured WIT payload contains credential-like data: " + fatal);
    }
  }

  private static Integer idFromUrl(String url) {
    if (!hasText(url)) {
      return null;
    }
    Matcher matcher = WORK_ITEM_URL_ID.matcher(url);
    if (!matcher.find()) {
      return null;
    }
    return Integer.valueOf(Integer.parseInt(matcher.group(1)));
  }

  private static List<WitWorkItem> parseWorkItemsBatch(String text) throws TfvcException {
    Map<String, Object> root = Json.asObject(Json.parse(text));
    return Json.mapList(root.get("value"), WitWorkItem::fromJson);
  }

  private static boolean hasText(String value) {
    return value != null && !value.trim().isEmpty();
  }

  public static final class SanitizedCapture {
    private final String relationJson;
    private final String workItemsBatchJson;

    private SanitizedCapture(String relationJson, String workItemsBatchJson) {
      this.relationJson = relationJson;
      this.workItemsBatchJson = workItemsBatchJson;
    }

    public String getRelationJson() {
      return relationJson;
    }

    public String getWorkItemsBatchJson() {
      return workItemsBatchJson;
    }
  }

  private static final class IdMapper {
    private final Map<Integer, Integer> ids = new LinkedHashMap<Integer, Integer>();
    private int next = 101;

    private int mapPositive(int original) {
      if (original <= 0) {
        throw new IllegalArgumentException("Captured WIT id must be positive: " + original);
      }
      Integer key = Integer.valueOf(original);
      Integer mapped = ids.get(key);
      if (mapped == null) {
        mapped = Integer.valueOf(next++);
        ids.put(key, mapped);
      }
      return mapped.intValue();
    }
  }
}
