// Which courses were looked at, and when: "Baru" beside a course is for what came after that
// (native/shared CourseStore.kt). Kept per account beside its other data, so it leaves with it.

import type { CourseId, CourseSnapshot, KeyValueStore, UnixSeconds, UserId } from '../types';
import { materialsOf, type Material } from './course-page';

/** By course id. */
export type CoursesSeen = Record<string, UnixSeconds>;

const seenKey = (userId: UserId) => `u:${userId}:coursesSeen`;

export async function readCoursesSeen(store: KeyValueStore, userId: UserId): Promise<CoursesSeen> {
  return (await store.get<CoursesSeen>(seenKey(userId))) ?? {};
}

export async function markCourseSeen(store: KeyValueStore, userId: UserId, courseId: CourseId, now: UnixSeconds): Promise<void> {
  await store.set(seenKey(userId), { ...(await readCoursesSeen(store, userId)), [String(courseId)]: now });
}

/** The newest material that came since the course was last looked at; null when there is none. */
export function unseenMaterial(snapshot: CourseSnapshot | undefined, seenAt: UnixSeconds | undefined, now: UnixSeconds): Material | null {
  return materialsOf(snapshot, now)?.find((x) => x.fresh && x.since > (seenAt ?? 0)) ?? null;
}
