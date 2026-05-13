package org.jetbrains.tfsIntegration.checkin;

import com.intellij.mock.MockProgressIndicator;
import com.intellij.openapi.progress.ProcessCanceledException;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.progress.ProgressManager;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.Pair;
import com.intellij.openapi.util.text.StringUtil;
import com.intellij.openapi.vcs.CheckinProjectPanel;
import com.intellij.openapi.vcs.FilePath;
import com.intellij.openapi.vcs.VcsException;
import com.intellij.openapi.vcs.actions.VcsContextFactory.SERVICE;
import com.intellij.util.ArrayUtilRt;
import com.intellij.util.containers.ContainerUtil;
import com.intellij.util.containers.MultiMap;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.Annotation;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.CheckinNoteFieldDefinition;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.CheckinWorkItemAction;
import java.io.File;
import java.io.IOException;
import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import org.jdom.JDOMException;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.core.TFSVcs;
import org.jetbrains.tfsIntegration.core.configuration.TFSConfigurationManager;
import org.jetbrains.tfsIntegration.core.configuration.TfsCheckinPoliciesCompatibility;
import org.jetbrains.tfsIntegration.core.tfs.ItemPath;
import org.jetbrains.tfsIntegration.core.tfs.ServerInfo;
import org.jetbrains.tfsIntegration.core.tfs.TfsExecutionUtil;
import org.jetbrains.tfsIntegration.core.tfs.VersionControlPath;
import org.jetbrains.tfsIntegration.core.tfs.WorkItemsCheckinParameters;
import org.jetbrains.tfsIntegration.core.tfs.WorkspaceInfo;
import org.jetbrains.tfsIntegration.core.tfs.WorkstationHelper;
import org.jetbrains.tfsIntegration.core.tfs.workitems.WorkItem;
import org.jetbrains.tfsIntegration.exceptions.OperationFailedException;
import org.jetbrains.tfsIntegration.exceptions.TfsException;

public class CheckinParameters {
   private final CheckinProjectPanel myPanel;
   private Map<ServerInfo, CheckinParameters.ServerData> myData;
   private boolean myPoliciesEvaluated;
   private String myOverrideReason;
   private String myPoliciesLoadError;

   private CheckinParameters(CheckinProjectPanel panel, @NotNull Map<ServerInfo, CheckinParameters.ServerData> data, boolean policiesEvaluated, String policiesLoadError) {
      if (data == null) {
         $$$reportNull$$$0(0);
      }      this.myPanel = panel;
      this.myData = data;
      this.myPoliciesEvaluated = policiesEvaluated;
      this.myPoliciesLoadError = policiesLoadError;
   }

   public CheckinParameters(final CheckinProjectPanel panel, final boolean evaluatePolicies) throws OperationFailedException {      this.myPanel = panel;
      final Collection<FilePath> filePaths = new ArrayList(panel.getFiles().size());
      Iterator var4 = panel.getFiles().iterator();

      while(var4.hasNext()) {
         File file = (File)var4.next();
         FilePath filePath = SERVICE.getInstance().createFilePathOn(file);
         if (TFSVcs.isUnderTFS(filePath, this.myPanel.getProject())) {
            filePaths.add(filePath);
         }
      }

      TfsExecutionUtil.ResultWithError<Void> result = TfsExecutionUtil.executeInBackground("Validating Checkin", panel.getProject(), new TfsExecutionUtil.VoidProcess() {
         public void run() throws TfsException, VcsException {
            ProgressIndicator pi = ProgressManager.getInstance().getProgressIndicator();
            if (pi == null) {
               pi = new MockProgressIndicator();
            }

            ((ProgressIndicator)pi).setText("Loading checkin notes and policy definitions");
            final MultiMap<ServerInfo, String> serverToProjects = MultiMap.createSet();
            final Map<ServerInfo, Collection<FilePath>> serverToFiles = new HashMap();
            WorkstationHelper.processByWorkspacesWithExplicitMappings(filePaths, false, panel.getProject(), new WorkstationHelper.VoidProcessDelegate() {
               public void executeRequest(WorkspaceInfo workspace, List<ItemPath> paths) throws TfsException {
                  Collection<FilePath> files = (Collection)serverToFiles.get(workspace.getServer());
                  if (files == null) {
                     files = new ArrayList();
                     serverToFiles.put(workspace.getServer(), files);
                  }

                  Iterator var4 = paths.iterator();

                  while(var4.hasNext()) {
                     ItemPath path = (ItemPath)var4.next();
                     serverToProjects.putValue(workspace.getServer(), VersionControlPath.getPathToProject(path.getServerPath()));
                     ((Collection)files).add(path.getLocalPath());
                  }

               }
            });
            if (serverToProjects.isEmpty()) {
               throw new OperationFailedException("Team Foundation Server mappings not found.");
            } else {
               ((ProgressIndicator)pi).checkCanceled();
               List<ServerInfo> sortedServers = new ArrayList(serverToProjects.keySet());
               Collections.sort(sortedServers, (o1, o2) -> {
                  return o1.getPresentableUri().compareTo(o2.getPresentableUri());
               });
               Map<ServerInfo, CheckinParameters.ServerData> data = new LinkedHashMap();
               StringBuilder policiesLoadError = new StringBuilder();
               Iterator var7 = sortedServers.iterator();

               label178:
               while(var7.hasNext()) {
                  ServerInfo server = (ServerInfo)var7.next();
                  Collection<String> teamProjects = serverToProjects.get(server);
                  List<CheckinNoteFieldDefinition> checkinNoteDefinitions = server.getVCS().queryCheckinNoteDefinition(teamProjects, CheckinParameters.this.myPanel.getProject(), (String)null);
                  ((ProgressIndicator)pi).checkCanceled();
                  Map<String, CheckinNoteFieldDefinition> nameToDefinition = new HashMap();
                  Iterator var12 = checkinNoteDefinitions.iterator();

                  while(true) {
                     CheckinNoteFieldDefinition definition;
                     do {
                        if (!var12.hasNext()) {
                           List<CheckinNoteFieldDefinition> sortedDefinitions = new ArrayList(nameToDefinition.values());
                           Collections.sort(sortedDefinitions, (o1, o2) -> {
                              return o1.get_do() - o2.get_do();
                           });
                           List<CheckinParameters.CheckinNote> checkinNotes = new ArrayList(sortedDefinitions.size());
                           Iterator var14 = sortedDefinitions.iterator();

                           while(var14.hasNext()) {
                              CheckinNoteFieldDefinition checkinNote = (CheckinNoteFieldDefinition)var14.next();
                              checkinNotes.add(new CheckinParameters.CheckinNote(checkinNote.getName(), checkinNote.getReq()));
                           }

                           Map<String, CheckinParameters.TeamProjectData> project2policies = new HashMap();
                           Iterator var31 = teamProjects.iterator();

                           while(var31.hasNext()) {
                              String teamProject = (String)var31.next();
                              project2policies.put(teamProject, new CheckinParameters.TeamProjectData());
                           }

                           try {
                              Collection<Annotation> overridesAnnotations = new ArrayList();
                              Iterator var33 = teamProjects.iterator();

                              while(var33.hasNext()) {
                                 String teamProjectPath = (String)var33.next();
                                 overridesAnnotations.addAll(server.getVCS().queryAnnotations("IntellijOverrides", teamProjectPath, CheckinParameters.this.myPanel.getProject(), (String)null, false));
                              }

                              boolean teamExplorerFound = TFSConfigurationManager.getInstance().getCheckinPoliciesCompatibility().teamExplorer;
                              boolean teampriseFound = TFSConfigurationManager.getInstance().getCheckinPoliciesCompatibility().teamprise;
                              Iterator var18 = overridesAnnotations.iterator();

                              String teamProjectPathx;
                              while(var18.hasNext()) {
                                 Annotation annotationx = (Annotation)var18.next();
                                 if (annotationx.getValue() != null) {
                                    teamProjectPathx = VersionControlPath.getPathToProject(annotationx.getItem());
                                    TfsCheckinPoliciesCompatibility override = TfsCheckinPoliciesCompatibility.fromOverridesAnnotationValue(annotationx.getValue());
                                    ((CheckinParameters.TeamProjectData)project2policies.get(teamProjectPathx)).myCompatibility = override;
                                    teamExplorerFound |= override.teamExplorer;
                                    teampriseFound |= override.teamprise;
                                 }
                              }

                              CheckinParameters.TeamProjectData teamProjectData;
                              Iterator var23;
                              PolicyDescriptor descriptor;
                              ArrayList annotations;
                              Iterator var37;
                              Annotation annotation;
                              String teamProjectx;
                              if (teamExplorerFound) {
                                 annotations = new ArrayList();
                                 var37 = teamProjects.iterator();

                                 while(var37.hasNext()) {
                                    teamProjectPathx = (String)var37.next();
                                    annotations.addAll(server.getVCS().queryAnnotations("CheckinPolicies", teamProjectPathx, CheckinParameters.this.myPanel.getProject(), (String)null, false));
                                 }

                                 var37 = annotations.iterator();

                                 label153:
                                 while(true) {
                                    do {
                                       do {
                                          if (!var37.hasNext()) {
                                             break label153;
                                          }

                                          annotation = (Annotation)var37.next();
                                       } while(annotation.getValue() == null);

                                       teamProjectx = VersionControlPath.getPathToProject(annotation.getItem());
                                       teamProjectData = (CheckinParameters.TeamProjectData)project2policies.get(teamProjectx);
                                    } while(!teamProjectData.myCompatibility.teamExplorer);

                                    var23 = StatelessPolicyParser.parseDescriptors(annotation.getValue()).iterator();

                                    while(var23.hasNext()) {
                                       descriptor = (PolicyDescriptor)var23.next();
                                       if (descriptor.isEnabled()) {
                                          teamProjectData.myPolicies.add(descriptor);
                                       }
                                    }
                                 }
                              }

                              if (teampriseFound) {
                                 annotations = new ArrayList();
                                 var37 = teamProjects.iterator();

                                 while(var37.hasNext()) {
                                    teamProjectPathx = (String)var37.next();
                                    annotations.addAll(server.getVCS().queryAnnotations("TeampriseCheckinPolicies", teamProjectPathx, CheckinParameters.this.myPanel.getProject(), (String)null, false));
                                 }

                                 var37 = annotations.iterator();

                                 label129:
                                 while(true) {
                                    do {
                                       do {
                                          if (!var37.hasNext()) {
                                             break label129;
                                          }

                                          annotation = (Annotation)var37.next();
                                       } while(annotation.getValue() == null);

                                       teamProjectx = VersionControlPath.getPathToProject(annotation.getItem());
                                       teamProjectData = (CheckinParameters.TeamProjectData)project2policies.get(teamProjectx);
                                    } while(!teamProjectData.myCompatibility.teamprise);

                                    var23 = StatefulPolicyParser.parseDescriptors(annotation.getValue()).iterator();

                                    while(var23.hasNext()) {
                                       descriptor = (PolicyDescriptor)var23.next();
                                       if (descriptor.isEnabled()) {
                                          teamProjectData.myPolicies.add(descriptor);
                                       }
                                    }
                                 }
                              }
                           } catch (PolicyParseException var25) {
                              policiesLoadError.append(var25.getMessage());
                           } catch (JDOMException var26) {
                              policiesLoadError.append(var26.getMessage());
                           } catch (IOException var27) {
                              policiesLoadError.append(var27.getMessage());
                           }

                           ((ProgressIndicator)pi).checkCanceled();
                           data.put(server, new CheckinParameters.ServerData(checkinNotes, new WorkItemsCheckinParameters(), (Collection)serverToFiles.get(server), project2policies));
                           continue label178;
                        }

                        definition = (CheckinNoteFieldDefinition)var12.next();
                     } while(nameToDefinition.containsKey(definition.getName()) && !definition.getReq());

                     nameToDefinition.put(definition.getName(), definition);
                  }
               }

               CheckinParameters.this.myPoliciesLoadError = policiesLoadError.length() > 0 ? policiesLoadError.toString() : null;
               CheckinParameters.this.myData = data;
               if (evaluatePolicies) {
                  ((ProgressIndicator)pi).setText("Evaluating checkin policies");
                  CheckinParameters.this.evaluatePolicies((ProgressIndicator)pi);
                  CheckinParameters.this.myPoliciesEvaluated = true;
               }

            }
         }
      });
      if (this.myData == null) {
         throw new OperationFailedException(result.cancelled ? "Validation cancelled by user" : result.error.getMessage());
      } else {
         this.validateNotes();
      }
   }

   public boolean policiesEvaluated() {
      return this.myPoliciesEvaluated;
   }

   public String getPoliciesLoadError() {
      return this.myPoliciesLoadError;
   }

   public void evaluatePolicies(ProgressIndicator pi) {
      Entry entry;
      ArrayList allFailures;
      for(Iterator var2 = this.myData.entrySet().iterator(); var2.hasNext(); ((CheckinParameters.ServerData)entry.getValue()).myPolicyFailures = allFailures) {
         entry = (Entry)var2.next();
         PolicyContext context = this.createPolicyContext((ServerInfo)entry.getKey());
         allFailures = new ArrayList();
         Iterator var6 = ((CheckinParameters.ServerData)entry.getValue()).myPolicies.entrySet().iterator();

         label65:
         while(var6.hasNext()) {
            Entry<String, CheckinParameters.TeamProjectData> teamProjectDataEntry = (Entry)var6.next();
            Iterator var8 = ((CheckinParameters.TeamProjectData)teamProjectDataEntry.getValue()).myPolicies.iterator();

            while(true) {
               while(true) {
                  if (!var8.hasNext()) {
                     continue label65;
                  }

                  PolicyDescriptor descriptor = (PolicyDescriptor)var8.next();

                  PolicyBase policy;
                  String message;
                  try {
                     policy = CheckinPoliciesManager.find(descriptor.getType());
                  } catch (DuplicatePolicyIdException var16) {
                     message = MessageFormat.format("Several checkin policies with the same id found: ''{0}''.\nPlease review your extensions.", var16.getDuplicateId());
                     allFailures.add(new PolicyFailure(CheckinPoliciesManager.DUMMY_POLICY, "Duplicate checkin policy id", message));
                     continue label65;
                  }

                  if (policy == null) {
                     if (((CheckinParameters.TeamProjectData)teamProjectDataEntry.getValue()).myCompatibility.nonInstalled) {
                        allFailures.add(new NotInstalledPolicyFailure(descriptor.getType(), !(descriptor instanceof StatefulPolicyDescriptor)));
                     }
                  } else {
                     pi.setText(MessageFormat.format("Evaluating checkin policy: {0}", policy.getPolicyType().getName()));
                     pi.setText2("");
                     String tooltip;
                     if (descriptor instanceof StatefulPolicyDescriptor) {
                        try {
                           policy.loadState(((StatefulPolicyDescriptor)descriptor).getConfiguration().clone());
                        } catch (ProcessCanceledException var17) {
                           throw var17;
                        } catch (RuntimeException var18) {
                           TFSVcs.LOG.warn(var18);
                           message = MessageFormat.format("Cannot load configuration of checkin policy ''{0}''", policy.getPolicyType().getName());
                           tooltip = MessageFormat.format("The following error occured while loading: {0}", var18.getMessage());
                           allFailures.add(new PolicyFailure(CheckinPoliciesManager.DUMMY_POLICY, message, tooltip));
                           continue;
                        }
                     }

                     try {
                        PolicyFailure[] failures = policy.evaluate(context, pi);
                        ContainerUtil.addAll(allFailures, failures);
                     } catch (ProcessCanceledException var14) {
                        throw var14;
                     } catch (RuntimeException var15) {
                        TFSVcs.LOG.warn(var15);
                        message = MessageFormat.format("Cannot evaluate checkin policy ''{0}''", policy.getPolicyType().getName());
                        tooltip = MessageFormat.format("The following error occured while evaluating: {0}", var15.getMessage());
                        allFailures.add(new PolicyFailure(CheckinPoliciesManager.DUMMY_POLICY, message, tooltip));
                     }

                     pi.checkCanceled();
                  }
               }
            }
         }
      }

      this.myPoliciesEvaluated = true;
   }

   public PolicyContext createPolicyContext(ServerInfo server) {
      final CheckinParameters.ServerData serverData = (CheckinParameters.ServerData)this.myData.get(server);
      return new PolicyContext() {
         public Collection<FilePath> getFiles() {
            return Collections.unmodifiableCollection(serverData.myFiles);
         }

         public Project getProject() {
            return CheckinParameters.this.myPanel.getProject();
         }

         public String getCommitMessage() {
            return CheckinParameters.this.myPanel.getCommitMessage();
         }

         public Map<WorkItem, PolicyContext.WorkItemAction> getWorkItems() {
            Map<WorkItem, PolicyContext.WorkItemAction> result = new HashMap(serverData.myWorkItems.getWorkItemsActions().size());
            Iterator var2 = serverData.myWorkItems.getWorkItemsActions().entrySet().iterator();

            while(var2.hasNext()) {
               Entry<WorkItem, CheckinWorkItemAction> entry = (Entry)var2.next();
               result.put(entry.getKey(), entry.getValue() == CheckinWorkItemAction.Associate ? PolicyContext.WorkItemAction.Associate : PolicyContext.WorkItemAction.Resolve);
            }

            return result;
         }
      };
   }

   public boolean evaluationEnabled() {
      Iterator var1 = this.myData.values().iterator();

      while(var1.hasNext()) {
         CheckinParameters.ServerData data = (CheckinParameters.ServerData)var1.next();
         Iterator var3 = data.myPolicies.values().iterator();

         while(var3.hasNext()) {
            CheckinParameters.TeamProjectData teamProjectData = (CheckinParameters.TeamProjectData)var3.next();
            if (teamProjectData.myCompatibility.teamExplorer || teamProjectData.myCompatibility.teamprise) {
               return true;
            }
         }
      }

      return false;
   }

   @Nullable
   public Pair<String, CheckinParameters.Severity> getValidationMessage(CheckinParameters.Severity severity) {
      StringBuilder result = new StringBuilder();
      CheckinParameters.Severity resultingSeverity = CheckinParameters.Severity.WARNING;
      boolean checkError = severity == CheckinParameters.Severity.ERROR || severity == CheckinParameters.Severity.BOTH;
      boolean checkWarning = severity == CheckinParameters.Severity.WARNING || severity == CheckinParameters.Severity.BOTH;
      if (!this.myPoliciesEvaluated && checkWarning) {
         if (this.evaluationEnabled()) {
            result.append("Checkin policies were not evaluated");
         }

         checkWarning = false;
      }

      Iterator var6 = this.myData.entrySet().iterator();

      while(true) {
         Entry entry;
         CheckinParameters.ServerData data;
         do {
            if (!var6.hasNext()) {
               return result.length() > 0 ? Pair.create(result.toString(), resultingSeverity) : null;
            }

            entry = (Entry)var6.next();
            data = (CheckinParameters.ServerData)entry.getValue();
         } while((!checkError || data.myEmptyNotes.isEmpty()) && (!checkWarning || data.myPolicyFailures.isEmpty()));

         if (result.length() > 0) {
            result.append("\n");
         }

         if (this.myData.size() > 1) {
            result.append(((ServerInfo)entry.getKey()).getPresentableUri()).append("\n");
         }

         if (checkError && !data.myEmptyNotes.isEmpty()) {
            resultingSeverity = CheckinParameters.Severity.ERROR;
            String message;
            if (data.myEmptyNotes.size() > 1) {
               message = MessageFormat.format("Checkin notes ''{0}'' are required to commit", StringUtil.join(ArrayUtilRt.toStringArray(data.myEmptyNotes), "', '"));
            } else {
               message = MessageFormat.format("Checkin note ''{0}'' is required to commit", data.myEmptyNotes.iterator().next());
            }

            result.append(message);
         }

         if (checkWarning && !data.myPolicyFailures.isEmpty()) {
            if (checkError && !data.myEmptyNotes.isEmpty()) {
               result.append("\n");
            }

            result.append("Checkin policy warnings found");
         }
      }
   }

   public void validateNotes() {
      CheckinParameters.ServerData serverData;
      ArrayList emptyNotes;
      for(Iterator var1 = this.myData.values().iterator(); var1.hasNext(); serverData.myEmptyNotes = emptyNotes) {
         serverData = (CheckinParameters.ServerData)var1.next();
         emptyNotes = new ArrayList();
         Iterator var4 = serverData.myCheckinNotes.iterator();

         while(var4.hasNext()) {
            CheckinParameters.CheckinNote checkinNote = (CheckinParameters.CheckinNote)var4.next();
            if (checkinNote.required && StringUtil.isEmptyOrSpaces(checkinNote.value)) {
               emptyNotes.add(checkinNote.name);
            }
         }
      }

   }

   public List<ServerInfo> getServers() {
      return new ArrayList(this.myData.keySet());
   }

   @NotNull
   public Set<String> getProjectPaths(@NotNull ServerInfo server) {
      if (server == null) {
         $$$reportNull$$$0(1);
      }

      Set var10000 = ((CheckinParameters.ServerData)this.myData.get(server)).myPolicies.keySet();
      if (var10000 == null) {
         $$$reportNull$$$0(2);
      }

      return var10000;
   }

   public List<CheckinParameters.CheckinNote> getCheckinNotes(ServerInfo server) {
      return Collections.unmodifiableList(((CheckinParameters.ServerData)this.myData.get(server)).myCheckinNotes);
   }

   public boolean hasEmptyNotes(ServerInfo server) {
      return !((CheckinParameters.ServerData)this.myData.get(server)).myEmptyNotes.isEmpty();
   }

   public boolean hasPolicyFailures(ServerInfo server) {
      CheckinParameters.ServerData serverData = (CheckinParameters.ServerData)this.myData.get(server);
      boolean evaluationEnabled = false;
      Iterator var4 = serverData.myPolicies.values().iterator();

      while(var4.hasNext()) {
         CheckinParameters.TeamProjectData teamProjectData = (CheckinParameters.TeamProjectData)var4.next();
         if (teamProjectData.myCompatibility.teamExplorer || teamProjectData.myCompatibility.teamprise) {
            evaluationEnabled = true;
            break;
         }
      }

      return evaluationEnabled && (!this.myPoliciesEvaluated || !serverData.myPolicyFailures.isEmpty());
   }

   public List<PolicyFailure> getFailures(ServerInfo server) {
      return !this.myPoliciesEvaluated ? Collections.emptyList() : Collections.unmodifiableList(((CheckinParameters.ServerData)this.myData.get(server)).myPolicyFailures);
   }

   public List<PolicyFailure> getAllFailures() {
      if (!this.myPoliciesEvaluated) {
         return Collections.emptyList();
      } else {
         List<PolicyFailure> result = new ArrayList();
         Iterator var2 = this.myData.values().iterator();

         while(var2.hasNext()) {
            CheckinParameters.ServerData data = (CheckinParameters.ServerData)var2.next();
            result.addAll(data.myPolicyFailures);
         }

         return result;
      }
   }

   public WorkItemsCheckinParameters getWorkItems(ServerInfo server) {
      return ((CheckinParameters.ServerData)this.myData.get(server)).myWorkItems;
   }

   public CheckinParameters createCopy() {
      Map<ServerInfo, CheckinParameters.ServerData> result = new LinkedHashMap(this.myData.size());
      Iterator var2 = this.myData.entrySet().iterator();

      while(var2.hasNext()) {
         Entry<ServerInfo, CheckinParameters.ServerData> entry = (Entry)var2.next();
         CheckinParameters.ServerData serverData = (CheckinParameters.ServerData)entry.getValue();
         List<CheckinParameters.CheckinNote> checkinNotesCopy = new ArrayList(serverData.myCheckinNotes.size());
         Iterator var6 = serverData.myCheckinNotes.iterator();

         while(var6.hasNext()) {
            CheckinParameters.CheckinNote original = (CheckinParameters.CheckinNote)var6.next();
            CheckinParameters.CheckinNote copy = new CheckinParameters.CheckinNote(original.name, original.required);
            copy.value = original.value;
            checkinNotesCopy.add(copy);
         }

         CheckinParameters.ServerData serverDataCopy = new CheckinParameters.ServerData(checkinNotesCopy, serverData.myWorkItems.createCopy(), serverData.myFiles, serverData.myPolicies);
         serverDataCopy.myEmptyNotes = new ArrayList(serverData.myEmptyNotes);
         serverDataCopy.myPolicyFailures = serverData.myPolicyFailures;
         result.put(entry.getKey(), serverDataCopy);
      }

      return new CheckinParameters(this.myPanel, result, this.myPoliciesEvaluated, this.myPoliciesLoadError);
   }

   public void setOverrideReason(String value) {
      this.myOverrideReason = value;
   }

   @Nullable
   public Pair<String, Map<String, String>> getPolicyOverride(ServerInfo server) {
      if (this.myOverrideReason == null) {
         return null;
      } else {
         Map<String, String> failures = new LinkedHashMap();
         Iterator var3 = ((CheckinParameters.ServerData)this.myData.get(server)).myPolicyFailures.iterator();

         while(var3.hasNext()) {
            PolicyFailure policyFailure = (PolicyFailure)var3.next();
            failures.put(policyFailure.getPolicyName(), policyFailure.getMessage());
         }

         return Pair.create(this.myOverrideReason, failures);
      }
   }

   public static enum Severity {
      ERROR,
      WARNING,
      BOTH;

      private Severity() {
      }
   }

   private static class ServerData {
      public final List<CheckinParameters.CheckinNote> myCheckinNotes;
      public final WorkItemsCheckinParameters myWorkItems;
      public List<PolicyFailure> myPolicyFailures;
      public List<String> myEmptyNotes;
      public final Collection<FilePath> myFiles;
      public final Map<String, CheckinParameters.TeamProjectData> myPolicies;

      private ServerData(List<CheckinParameters.CheckinNote> checkinNotes, WorkItemsCheckinParameters workItems, Collection<FilePath> files, Map<String, CheckinParameters.TeamProjectData> policies) {
         this.myCheckinNotes = checkinNotes;
         this.myWorkItems = workItems;
         this.myPolicies = policies;
         this.myFiles = files;
      }
   }

   private static class TeamProjectData {
      public TfsCheckinPoliciesCompatibility myCompatibility;
      public final List<PolicyDescriptor> myPolicies;

      private TeamProjectData() {
         this.myCompatibility = TFSConfigurationManager.getInstance().getCheckinPoliciesCompatibility();
         this.myPolicies = new ArrayList();
      }
   }

   public static class CheckinNote {
      @NotNull
      public final String name;
      public final boolean required;
      @Nullable
      public String value;

      private CheckinNote(String name, boolean required) {
         this.name = name;
         this.required = required;
      }
   }

   private static void $$$reportNull$$$0(int index) {
      throw new IllegalArgumentException("Argument for  parameter must not be null");
   }
}
