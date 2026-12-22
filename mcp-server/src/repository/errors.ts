export class TemperMcpError extends Error {
  readonly code: string;

  constructor(code: string, message: string) {
    super(message);
    this.name = 'TemperMcpError';
    this.code = code;
  }
}

export class AssignedProgramImmutableError extends TemperMcpError {
  constructor(programId: string) {
    super(
      'ASSIGNED_PROGRAM_IMMUTABLE',
      `Program ${programId} is assigned. Proposal writes create a new draft version and never mutate an assigned program.`,
    );
  }
}

export class NotFoundError extends TemperMcpError {
  constructor(kind: string, id: string) {
    super('NOT_FOUND', `${kind} ${id} was not found.`);
  }
}
