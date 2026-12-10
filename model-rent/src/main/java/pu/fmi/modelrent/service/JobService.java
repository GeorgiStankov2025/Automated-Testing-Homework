package pu.fmi.modelrent.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import pu.fmi.modelrent.exception.ModelRentException;
import pu.fmi.modelrent.model.AiModel;
import pu.fmi.modelrent.model.Client;
import pu.fmi.modelrent.model.Job;
import pu.fmi.modelrent.model.enums.JobStatus;
import pu.fmi.modelrent.model.enums.ModelSize;
import pu.fmi.modelrent.model.enums.Role;
import pu.fmi.modelrent.repository.ModelRepository;

/**
 * Приема, стартира, приключва и отказва задачи.
 *
 * <p>Правила:
 * - студентите не могат да ползват LARGE модели;
 * - месечната квота се брои от вече използваните токени + токените на новата задача;
 * - едно копие на модел изпълнява само една задача (RUNNING) наведнъж.
 */
public class JobService {

  private final ModelRepository modelRepository;
  private final PriceCalculator priceCalculator;
  private final List<Job> jobs = new ArrayList<>();

  public JobService(ModelRepository modelRepository, PriceCalculator priceCalculator) {
    this.modelRepository = modelRepository;
    this.priceCalculator = priceCalculator;
  }

  public Job submitJob(Client client, String modelName, long tokens) {
    if (client == null) {
      throw new ModelRentException("Client is required");
    }

    AiModel model = modelRepository.findByName(modelName);
    if (model == null) {
      throw new ModelRentException("Model not found");
    }

    if (client.getRole() == Role.STUDENT && model.getSize() == ModelSize.LARGE) {
      throw new ModelRentException("Role does not allow this model");
    }

    Role role = client.getRole();
    if (!role.hasUnlimitedQuota()
        && client.getUsedTokensThisMonth() + tokens > role.getMonthlyTokenQuota()) {
      throw new ModelRentException("Monthly quota exceeded");
    }

    BigDecimal price = priceCalculator.calculate(model, tokens, role);

    Job job = new Job((long) jobs.size() + 1, client, model, tokens, price);
    jobs.add(job);
    return job;
  }

  public Job startJob(Long jobId) {
    Job job = getExistingJob(jobId);

    if (job.getStatus() != JobStatus.QUEUED) {
      throw new ModelRentException("Job is not queued");
    }
    if (job.getModel().isBusy()) {
      throw new ModelRentException("Model is busy");
    }

    job.getModel().setBusy(true);
    job.setStatus(JobStatus.RUNNING);
    return job;
  }

  public Job completeJob(Long jobId) {
    Job job = getExistingJob(jobId);

    if (job.getStatus() != JobStatus.RUNNING) {
      throw new ModelRentException("Job is not running");
    }

    job.getModel().setBusy(false);
    job.getClient().addUsedTokens(job.getTokens());
    job.setStatus(JobStatus.COMPLETED);
    return job;
  }

  public Job cancelJob(Long jobId) {
    Job job = getExistingJob(jobId);

    if (job.getStatus() != JobStatus.QUEUED) {
      throw new ModelRentException("Only queued jobs can be canceled");
    }

    job.setStatus(JobStatus.CANCELED);
    return job;
  }

  /** Връща задачата с даденото id или null, ако няма такава. */
  public Job findJob(Long jobId) {
    return jobs.stream()
        .filter(job -> job.getId().equals(jobId))
        .findFirst()
        .orElse(null);
  }

  public List<Job> findAllJobs() {
    return jobs;
  }

  private Job getExistingJob(Long jobId) {
    Job job = findJob(jobId);
    if (job == null) {
      throw new ModelRentException("Job not found");
    }
    return job;
  }
}
