package org.jetbrains.tfsIntegration.core.tfs;

import com.intellij.util.containers.ContainerUtil;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.Failure;

import java.util.ArrayList;
import java.util.Collection;

public class ResultWithFailures<T> {
  private final Collection<T> result = new ArrayList<T>();
  private final Collection<Failure> failures = new ArrayList<Failure>();

  public ResultWithFailures(T[] result, Failure[] failures) {
    if (result != null) {
      ContainerUtil.addAll(this.result, result);
    }

    if (failures != null) {
      ContainerUtil.addAll(this.failures, failures);
    }
  }

  public ResultWithFailures() {
  }

  public Collection<T> getResult() {
    return result;
  }

  public Collection<Failure> getFailures() {
    return failures;
  }

  public static <T> ResultWithFailures<T> merge(Collection<? extends ResultWithFailures<T>> results) {
    ResultWithFailures<T> result = new ResultWithFailures<T>();
    for (ResultWithFailures<T> item : results) {
      result.getResult().addAll(item.getResult());
      result.getFailures().addAll(item.getFailures());
    }
    return result;
  }
}
