package com.iyzipay.archive.hashchain;

import java.util.ArrayList;
import java.util.List;

public class MerkleTree {

    public String buildRoot(List<String> leafHashes) {
        if (leafHashes == null || leafHashes.isEmpty()) {
            return HashChainManager.sha256("empty_merkle");
        }
        List<String> level = new ArrayList<String>(leafHashes);
        while (level.size() > 1) {
            List<String> next = new ArrayList<String>();
            for (int i = 0; i < level.size(); i += 2) {
                String left = level.get(i);
                String right = (i + 1 < level.size()) ? level.get(i + 1) : left;
                next.add(HashChainManager.sha256(left + "||" + right));
            }
            level = next;
        }
        return level.get(0);
    }

    public boolean verifyProof(String leafHash, int leafIndex, List<String> proofHashes, String rootHash) {
        if (leafHash == null || rootHash == null) {
            return false;
        }
        String current = leafHash;
        int idx = leafIndex;
        for (String sibling : proofHashes) {
            if (idx % 2 == 0) {
                current = HashChainManager.sha256(current + "||" + sibling);
            } else {
                current = HashChainManager.sha256(sibling + "||" + current);
            }
            idx = idx / 2;
        }
        return rootHash.equals(current);
    }

    public List<String> generateProof(List<String> leafHashes, int leafIndex) {
        List<String> proof = new ArrayList<String>();
        if (leafHashes == null || leafHashes.isEmpty()) {
            return proof;
        }
        List<String> level = new ArrayList<String>(leafHashes);
        int idx = leafIndex;
        while (level.size() > 1) {
            List<String> next = new ArrayList<String>();
            for (int i = 0; i < level.size(); i += 2) {
                String left = level.get(i);
                String right = (i + 1 < level.size()) ? level.get(i + 1) : left;
                if (i == idx) {
                    proof.add(right);
                } else if (i + 1 == idx) {
                    proof.add(left);
                }
                next.add(HashChainManager.sha256(left + "||" + right));
            }
            level = next;
            idx = idx / 2;
        }
        return proof;
    }
}
