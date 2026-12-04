const checks = [
  ['Repository Checks · 저장소 규칙 검사', process.env.HYGIENE_ENABLED, process.env.HYGIENE_RESULT],
  ['Backend Tests · 백엔드 전체 회귀 테스트', process.env.JAVA_ENABLED, process.env.JAVA_RESULT],
  ['API & Data Contracts · API·데이터 계약 검증', process.env.CONTRACT_ENABLED, process.env.CONTRACT_RESULT],
  ['AI Quality Checks · AI 테스트 및 품질 평가', process.env.AI_ENABLED, process.env.AI_RESULT],
];

const failures = [];
for (const [displayName, enabled, result] of checks) {
  if (!['true', 'false'].includes(enabled)) failures.push(`${displayName}: invalid enabled flag '${enabled ?? ''}'`);
  else if (!result) failures.push(`${displayName}: missing job result`);
  else if (enabled === 'true' && result !== 'success') failures.push(`${displayName}: required check finished as '${result}'`);
  else if (enabled === 'false' && result !== 'skipped') failures.push(`${displayName}: check not selected must be skipped, received '${result}'`);
}

if (failures.length > 0) {
  console.error(`Required Checks · 필수 검사 결과 종합 실패:\n${failures.map((failure) => `- ${failure}`).join('\n')}`);
  process.exitCode = 1;
} else {
  console.log('Required Checks · 필수 검사 결과 종합 통과');
}
