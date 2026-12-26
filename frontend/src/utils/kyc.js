import { KYC_DOCUMENTS } from '@/config/company';

// All required documents with where they stand, also those that were never uploaded
export const kycDocuments = (member) =>
  KYC_DOCUMENTS.map((doc) => ({ ...doc, status: 'not_uploaded', ...member?.kyc?.[doc.id] }));

const GROUPS = [
  ['not_uploaded', 'Still to upload'],
  ['rejected', 'Rejected, to upload again'],
  ['pending', 'Waiting for approval'],
];

// What is still open: [{ status, label, names }], empty once everything is approved
export const kycOpenItems = (member) => {
  const documents = kycDocuments(member);
  return GROUPS.map(([status, label]) => ({
    status,
    label,
    names: documents
      .filter((d) => d.status === status)
      .map((d) => d.name)
      .join(', '),
  })).filter((group) => group.names);
};
