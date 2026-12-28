package clausewake.compare;

import clausewake.read.Box;
import clausewake.read.Contract;
import clausewake.read.Unit;
import java.util.List;

/**
 * The result of a comparison. It holds everything that the command line and the viewer show, so
 * that both show the same.
 */
public record Report(
    Document old, Document now, Summary summary, List<Finding> findings, List<String> notices) {

  /** "Certain", or "please check" when a person has to confirm how two clauses belong together. */
  public enum Certainty {
    CERTAIN,
    PLEASE_CHECK
  }

  public enum Kind {
    REWORDED,
    ADDED,
    REMOVED,
    MOVED,
    /** The words stayed the same, but the clause they name is another one now, or is gone. */
    REFERENCE
  }

  public record Document(
      List<Contract.Page> pages,
      List<Passage> units,
      List<Contract.SetAside> setAside,
      List<String> notices) {}

  /** A unit of one version with its full text and its lines on the page. */
  public record Passage(int unit, Unit.Kind kind, String label, String text, List<Box> lines) {}

  /** What did not become a finding is counted here, so that nothing disappears silently. */
  public record Summary(
      int unchanged,
      int renumbered,
      int referencesUpdated,
      int certainFindings,
      int findingsToCheck,
      int certainEffects,
      int effectsToCheck) {}

  /**
   * @param title one sentence for a list
   * @param reasons why the finding is ranked where it is
   * @param old the place in the old version, or null for something new
   * @param now the place in the new version, or null for something removed
   * @param counterpart for an added or removed clause: the clause in the other version that may be
   *     its other form, or null
   * @param effects clauses reached through a definition that this change touches
   */
  public record Finding(
      int rank,
      Kind kind,
      Certainty certainty,
      String title,
      String detail,
      List<String> reasons,
      Place old,
      Place now,
      Place counterpart,
      List<DiffPart> diff,
      ReferenceChange reference,
      List<EffectGroup> effects) {}

  /** A unit and the words to highlight in it. */
  public record Place(int unit, String label, List<Box> highlights) {}

  public record DiffPart(Change change, String text) {
    public enum Change {
      SAME,
      REMOVED,
      ADDED
    }
  }

  /**
   * @param shown the words in the contract, such as "clause 5.1"
   * @param before the clause it named in the old version, or null
   * @param after the clause it names in the new version, or null
   * @param movedTo where the old clause is now, or null when it is gone
   * @param causes the changes that shifted the numbers
   */
  public record ReferenceChange(
      String shown, Place before, Place after, String movedTo, List<String> causes) {}

  /**
   * All clauses affected by one changed definition.
   *
   * @param change "changed", "added" or "removed"
   * @param direct clauses that use the term
   * @param indirect clauses that use another term whose definition depends on it
   * @param changedToo clauses that also use the term but were edited themselves, so they have or
   *     belong to their own finding
   */
  public record EffectGroup(
      String term,
      String change,
      List<Effect> direct,
      List<Effect> indirect,
      List<String> changedToo) {
    public int count() {
      return direct.size() + indirect.size();
    }
  }

  /**
   * @param path from the changed definition to the term that this clause uses
   */
  public record Effect(
      Certainty certainty, String label, Place old, Place now, List<PathStep> path) {}

  /**
   * One definition on the path.
   *
   * @param inOld true when the definition only exists in the old version
   */
  public record PathStep(String term, boolean inOld, Place place) {}
}
